/*
 * Copyright (c) 2026 OneLiteFeather
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

@file:OptIn(ExperimentalIngotStorageApi::class)

package net.onelitefeather.ingot.storage.gcs

import net.onelitefeather.ingot.storage.ExperimentalIngotStorageApi
import net.onelitefeather.ingot.storage.IngotStorageProviderFactory
import net.onelitefeather.ingot.storage.STORAGE_PROVIDER_API_VERSION
import net.onelitefeather.ingot.storage.StorageProviderContext

/**
 * The factory of the `gcs` storage type. The server finds it through the service file of the plugin jar and builds one provider per
 * repository. The settings are checked first, so a wrong key stops the repository before any client is built.
 *
 * The emulator switch `INGOT_GCS_ALLOW_EMULATOR_ENDPOINT` is read through [StorageProviderContext.environment] as
 * `GCS_ALLOW_EMULATOR_ENDPOINT`; the server applies the `INGOT_` name first and the `REPOSILITE_` fallback. An unset switch means `false`,
 * and a value other than `true` or `false` keeps every `gcs` repository from loading.
 */
class GcsStorageProviderFactory : IngotStorageProviderFactory<GcsStorageProvider, GcsStorageProviderSettings> {

    override val apiVersion: Int = STORAGE_PROVIDER_API_VERSION

    override val type: String = GCS_STORAGE_TYPE

    override val settingsType: Class<GcsStorageProviderSettings> = GcsStorageProviderSettings::class.java

    override fun create(context: StorageProviderContext, settings: GcsStorageProviderSettings): GcsStorageProvider {
        val emulatorEndpointAllowed = emulatorEndpointAllowed(context)
        settings.validationError(emulatorEndpointAllowed)?.let { error(it) }

        return GcsStorageProvider(
            failureFacade = context.failureFacade,
            client = GcsSdkObjectClient(
                storage = storageOptionsOf(settings).build().service,
                bucket = settings.bucket,
            ),
            objectPrefix = settings.objectPrefix(),
            chunkSize = settings.chunkSize.toInt(),
            bucket = settings.bucket,
        )
    }

    /**
     * The switch of the process. Blank counts as unset, and `true` or `false` are matched without regard to case and surrounding blanks,
     * as the account throttle switch matches them. Any other value fails the repository and never echoes the value.
     */
    private fun emulatorEndpointAllowed(context: StorageProviderContext): Boolean {
        val value = context.environment(EMULATOR_SWITCH_NAME)?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        return when {
            value.equals("true", ignoreCase = true) -> true
            value.equals("false", ignoreCase = true) -> false
            else -> error("$EMULATOR_SWITCH must be true or false, so no gcs repository is loaded")
        }
    }

}

/** The name of the switch without the `INGOT_` or `REPOSILITE_` prefix, as the storage provider context expects it. */
private const val EMULATOR_SWITCH_NAME = "GCS_ALLOW_EMULATOR_ENDPOINT"
