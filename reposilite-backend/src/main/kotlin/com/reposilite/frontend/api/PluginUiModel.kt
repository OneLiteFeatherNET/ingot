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
package com.reposilite.frontend.api

/**
 * A dashboard page a plugin contributes. It is data only: the dashboard draws the blocks with its own components,
 * and no field carries HTML, script or style. The plugin is not a field here, because the facade takes it from the
 * registering plugin, so a page cannot name another plugin's data routes.
 */
data class PluginUiPage(
    /** Lower case letters, digits and hyphens, at most 32 characters. Unique within the plugin. */
    val id: String,
    /** 1 to 60 characters. */
    val title: String,
    /** Optional, at most 200 characters. */
    val description: String? = null,
    /** One of [PluginUiModel.GROUPS]. */
    val group: String = PluginUiModel.DEFAULT_GROUP,
    /** An admin area of the identity model, or `*` for the full instance administrator. */
    val area: String,
    /** 1 to 30 blocks, drawn in order. */
    val blocks: List<PluginUiBlock>,
    /** Optional, one of [PluginUiModel.MOTIONS]. `none` makes the transition into the page an instant swap. Null means `route`. */
    val motion: String? = null,
) {

    /**
     * The constructor before [motion] was added. Plugins compiled against it still link and get a page without motion.
     * It repeats the defaults of the primary constructor, so the synthetic default constructor keeps its signature too.
     */
    constructor(
        id: String,
        title: String,
        description: String? = null,
        group: String = PluginUiModel.DEFAULT_GROUP,
        area: String,
        blocks: List<PluginUiBlock>,
    ) : this(id, title, description, group, area, blocks, motion = null)
}

/**
 * A block of a page. The `type` field of the JSON selects the shape. Every path is a server route below
 * `/api/plugins/<plugin>/`, checked at registration.
 */
sealed interface PluginUiBlock {

    val type: String

    /** Plain text, shown as text. 1 to 2000 characters. */
    data class Text(val text: String) : PluginUiBlock {
        override val type: String = "text"
    }

    /** The object a GET of [source] returns, shown as key and value rows. */
    data class KeyValue(val source: String) : PluginUiBlock {
        override val type: String = "keyValue"
    }

    /** The array a GET of [source] returns, shown as a table with [columns]. */
    data class Table(val source: String, val columns: List<PluginUiColumn>) : PluginUiBlock {
        override val type: String = "table"
    }

    /**
     * A JSON form. [source] is read with GET, and [target] receives the object with [method], which is PUT or POST.
     * [schema] is a JSON schema whose references must stay inside the document.
     */
    data class Form(
        val source: String,
        val target: String,
        val method: String,
        val schema: Map<String, Any?>,
        val uiSchema: Map<String, Any?>? = null,
    ) : PluginUiBlock {
        override val type: String = "form"
    }

    /** A button that sends [method] (POST, PUT or DELETE) to [path]. A [confirm] text is asked before it sends. */
    data class Action(
        val label: String,
        val method: String,
        val path: String,
        val confirm: String? = null,
        val danger: Boolean = false,
    ) : PluginUiBlock {
        override val type: String = "action"
    }

    /** The object a GET of [source] returns, polled every [refreshSeconds] while the page is visible. */
    data class Status(val source: String, val refreshSeconds: Int = 10) : PluginUiBlock {
        override val type: String = "status"
    }

    /**
     * A snippet shown as plain text, with a copy action. [text] is 1 to 4000 characters. [label] is an optional caption
     * of at most 60 characters. [language] is one of `plain`, `kotlin`, `groovy`, `xml` or `properties`, and names the
     * block for assistive technology only.
     */
    data class CodeBlock(val text: String, val label: String? = null, val language: String = "plain") : PluginUiBlock {
        override val type: String = "code"
    }

    /** A link to a same-origin [href], a path of the dashboard or a repository, opened in the same tab. */
    data class LinkBlock(val label: String, val href: String) : PluginUiBlock {
        override val type: String = "link"
    }

    /**
     * A list of items. The GET of [source] returns an object with `items`, each with a `title`, an optional `subtitle`,
     * `chips` and an optional same-origin `href`, and with `next`, an opaque cursor or null. [pageSize] is 1 to 100 items
     * per response. The rows are drawn, and the next page is asked for with the cursor.
     */
    data class ListBlock(val source: String, val pageSize: Int = 50) : PluginUiBlock {
        override val type: String = "list"
    }

    /**
     * Controls that narrow the list drawn after this block on the same page. The values are sent as query parameters
     * of that list. The page must have a [ListBlock] after the filter, and [controls] holds 1 to 6 controls.
     */
    data class FilterBlock(val controls: List<FilterControl>) : PluginUiBlock {
        override val type: String = "filter"
    }

    /**
     * One control of a [FilterBlock]. [key] is the query parameter, 1 to 32 letters or digits starting with a letter,
     * unique within the block, and `cursor` is reserved for paging. [label] is 1 to 60 characters.
     */
    sealed interface FilterControl {
        val key: String
        val label: String

        /** A free text field. Its value is sent as the query parameter [key]. */
        data class Text(override val key: String, override val label: String) : FilterControl

        /** A choice among [options], one of which is sent as the query parameter [key]. An empty choice sends nothing. */
        data class Select(override val key: String, override val label: String, val options: List<Option>) : FilterControl

        /** An option of a [Select]: the [value] sent to the server and the [label] shown to the visitor. */
        data class Option(val value: String, val label: String)
    }
}

/** A column of a [PluginUiBlock.Table]: the key of the object field and its heading. */
data class PluginUiColumn(val key: String, val label: String)

/**
 * A settings domain of the registering plugin, given a label and a menu group. The domain must be the plugin's own
 * settings domain, which the facade checks.
 */
data class PluginUiSection(
    val domain: String,
    val label: String,
    val group: String = PluginUiModel.DEFAULT_SECTION_GROUP,
)

/** The constants of the model, shared by the validator, the facade and the endpoints. */
object PluginUiModel {
    const val VERSION: Int = 1
    const val WILDCARD_AREA: String = "*"
    val GROUPS: List<String> = listOf("Repository", "Security", "System", "Support")
    /** The values of [PluginUiPage.motion]. A null motion means `route`. */
    val MOTIONS: List<String> = listOf("route", "none")
    const val DEFAULT_GROUP: String = "System"
    val SECTION_GROUPS: List<String> = listOf("Repository", "System")
    const val DEFAULT_SECTION_GROUP: String = "System"

    /** The settings domain name the dashboard reserves for its own address `/settings/plugins/...`. */
    const val RESERVED_DOMAIN: String = "plugins"

    const val MAX_PAGES: Int = 20
    /** Reader pages have their own count, separate from the admin pages of the plugin. */
    const val MAX_READER_PAGES: Int = 20
    const val MAX_BLOCKS: Int = 30
    const val MAX_MANIFEST_BYTES: Int = 64 * 1024
}

/** The manifest the dashboard reads from `GET /api/frontend/plugin-ui`. */
data class PluginUiManifest(
    val version: Int = PluginUiModel.VERSION,
    val pages: List<PluginUiManifestPage>,
    val sections: List<PluginUiManifestSection>,
    /** The names of the loaded server plugins. Names only, for any signed in caller. */
    val enabledPlugins: List<String>,
    /** One entry per plugin with an accepted stylesheet. Added in version 1, so a dashboard that does not know it ignores it. */
    val stylesheets: List<PluginUiManifestStylesheet> = emptyList(),
)

/** A stylesheet the dashboard loads. [path] is served from the server, and [sha256] is the digest of the served bytes. */
data class PluginUiManifestStylesheet(
    val plugin: String,
    val path: String,
    val sha256: String,
)

data class PluginUiManifestPage(
    val plugin: String,
    val id: String,
    val title: String,
    val description: String?,
    val group: String,
    val area: String,
    val blocks: List<PluginUiBlock>,
    /** `route` or `none`, or null when the page takes the route transition. Read by the dashboard. */
    val motion: String? = null,
) {
    companion object {
        fun of(plugin: String, page: PluginUiPage): PluginUiManifestPage =
            PluginUiManifestPage(plugin, page.id, page.title, page.description, page.group, page.area, page.blocks, page.motion)
    }
}

/**
 * The manifest of the reader pages, read from `GET /api/frontend/plugin-ui/readers` by every visitor. It names no
 * stylesheet and no plugin list, and its pages carry no area, because anonymous visitors may read them.
 */
data class PluginUiReaderManifest(
    val version: Int = PluginUiModel.VERSION,
    val pages: List<PluginUiReaderManifestPage>,
)

data class PluginUiReaderManifestPage(
    val plugin: String,
    val id: String,
    val title: String,
    val description: String?,
    val blocks: List<PluginUiBlock>,
)

data class PluginUiManifestSection(
    val plugin: String,
    val domain: String,
    val label: String,
    val group: String,
)
