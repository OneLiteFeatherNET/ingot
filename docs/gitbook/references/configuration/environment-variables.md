---
description: Reference for the environment variables and JVM system properties that Ingot and its container images read, with the mapping rules of the local configuration and the names that do not follow them.
---

# Environment variables

Ingot reads environment variables in four places: the local configuration, the entrypoint of the server image, the dashboard image and a few individual features. Only the first follows a general rule. This page lists all of them.

## Local configuration variables

Every key of the local configuration can be set from the environment. The keys and their defaults are in [Configuration file and startup parameters](configuration-and-startup.md#local-configuration-keys).

### Mapping rules

| Rule | Behavior |
| --- | --- |
| Name | `INGOT_LOCAL_<KEY>`, where `<KEY>` is the key name, for example `INGOT_LOCAL_SSLENABLED`. |
| Case | The whole variable name is matched without regard to case. Ingot upper-cases the names of all environment variables, then removes the prefix, then compares the rest with the key names without regard to case. `INGOT_LOCAL_SSLENABLED` and `ingot_local_sslEnabled` are the same variable. |
| No separators | The key name is written as it is, without extra underscores. `INGOT_LOCAL_SSL_ENABLED` matches no key. |
| Fallback prefix | `REPOSILITE_LOCAL_<KEY>` is read as well. When both prefixes set the same key, `INGOT_LOCAL_` wins. |
| Values | `Boolean` keys are `true` when the value is `true` in any case and `false` for every other value. `Int` and `Long` keys must be numbers, otherwise the start fails. `String` keys take the value as it is. |
| Unknown names | A variable with the prefix and no matching key is logged as a warning and ignored. |
| Persistence | The override is applied in memory. It is not written to `configuration.cdn`. |
| Logging | The log shows the key, the first character and the last character of the value. |
| File spelling | `INGOT_LOCAL_<KEY>_FILE` names a file whose content is the value. `REPOSILITE_LOCAL_<KEY>_FILE` is read as well, and `INGOT_` wins when both are set. See [File values](#file-values). |

System properties follow the same rules with the lower-case prefixes `ingot.local.` and `reposilite.local.`, for example `-Dingot.local.sslEnabled=true`. A system property wins over an environment variable. See [Order of precedence](configuration-and-startup.md#order-of-precedence).

### File values

A key can take its value from a file instead of a variable. A container platform mounts a secret as a file, and the variable names its path, so the secret does not have to be written into the manifest.

| Rule | Behavior |
| --- | --- |
| Name | `INGOT_LOCAL_<KEY>_FILE`, with `REPOSILITE_LOCAL_<KEY>_FILE` as the fallback. The system property form is `ingot.local.<key>.file`, and `reposilite.local.<key>.file` is its fallback. |
| Content | The content of the file, read as UTF-8, is the value. The line breaks at its end are removed. Nothing else is changed, so spaces inside the value and at its start are kept. An empty file gives the empty string. |
| Relative paths | A relative path is resolved against the working directory, as the path of `configuration.cdn` is. An absolute path is used as it is. |
| Plain variable wins | When one source sets both `INGOT_LOCAL_<KEY>` and `INGOT_LOCAL_<KEY>_FILE`, the plain variable is used, the file is not read, and the log has one warning that names both. The environment and the system properties are two sources, so a system property still wins over a file variable of the environment. |
| Unknown keys | A `_FILE` variable of a key that is not a local setting is logged as an unknown setting, and its file is not read. |
| Missing or unreadable file | The start stops before any port is bound. The process prints one line that names the variable and the path, and exits with status 1. The line never contains the content of the file. A file is refused when it does not exist, is a directory, cannot be read, or is not valid UTF-8. |
| Timing | The file is read once, at start. A change to the file takes effect at the next start, as a changed variable does. |

For example, `INGOT_LOCAL_KEYPASSWORD_FILE=/run/secrets/key-password` takes the key password from the file at that path.

### Variable names

| Key | `INGOT_` variable | `REPOSILITE_` fallback |
| --- | --- | --- |
| `hostname` | `INGOT_LOCAL_HOSTNAME` | `REPOSILITE_LOCAL_HOSTNAME` |
| `port` | `INGOT_LOCAL_PORT` | `REPOSILITE_LOCAL_PORT` |
| `database` | `INGOT_LOCAL_DATABASE` | `REPOSILITE_LOCAL_DATABASE` |
| `schemaLockTimeout` | `INGOT_LOCAL_SCHEMALOCKTIMEOUT` | `REPOSILITE_LOCAL_SCHEMALOCKTIMEOUT` |
| `sslEnabled` | `INGOT_LOCAL_SSLENABLED` | `REPOSILITE_LOCAL_SSLENABLED` |
| `sslPort` | `INGOT_LOCAL_SSLPORT` | `REPOSILITE_LOCAL_SSLPORT` |
| `keyPath` | `INGOT_LOCAL_KEYPATH` | `REPOSILITE_LOCAL_KEYPATH` |
| `keyPassword` | `INGOT_LOCAL_KEYPASSWORD` | `REPOSILITE_LOCAL_KEYPASSWORD` |
| `enforceSsl` | `INGOT_LOCAL_ENFORCESSL` | `REPOSILITE_LOCAL_ENFORCESSL` |
| `webThreadPool` | `INGOT_LOCAL_WEBTHREADPOOL` | `REPOSILITE_LOCAL_WEBTHREADPOOL` |
| `ioThreadPool` | `INGOT_LOCAL_IOTHREADPOOL` | `REPOSILITE_LOCAL_IOTHREADPOOL` |
| `databaseThreadPool` | `INGOT_LOCAL_DATABASETHREADPOOL` | `REPOSILITE_LOCAL_DATABASETHREADPOOL` |
| `databaseMaxLifetime` | `INGOT_LOCAL_DATABASEMAXLIFETIME` | `REPOSILITE_LOCAL_DATABASEMAXLIFETIME` |
| `databaseConnectionTimeout` | `INGOT_LOCAL_DATABASECONNECTIONTIMEOUT` | `REPOSILITE_LOCAL_DATABASECONNECTIONTIMEOUT` |
| `databaseKeepalive` | `INGOT_LOCAL_DATABASEKEEPALIVE` | `REPOSILITE_LOCAL_DATABASEKEEPALIVE` |
| `compressionStrategy` | `INGOT_LOCAL_COMPRESSIONSTRATEGY` | `REPOSILITE_LOCAL_COMPRESSIONSTRATEGY` |
| `idleTimeout` | `INGOT_LOCAL_IDLETIMEOUT` | `REPOSILITE_LOCAL_IDLETIMEOUT` |
| `bypassExternalCache` | `INGOT_LOCAL_BYPASSEXTERNALCACHE` | `REPOSILITE_LOCAL_BYPASSEXTERNALCACHE` |
| `cachedLogSize` | `INGOT_LOCAL_CACHEDLOGSIZE` | `REPOSILITE_LOCAL_CACHEDLOGSIZE` |
| `defaultFrontend` | `INGOT_LOCAL_DEFAULTFRONTEND` | `REPOSILITE_LOCAL_DEFAULTFRONTEND` |
| `basePath` | `INGOT_LOCAL_BASEPATH` | `REPOSILITE_LOCAL_BASEPATH` |
| `hideSettingsSecrets` | `INGOT_LOCAL_HIDESETTINGSSECRETS` | `REPOSILITE_LOCAL_HIDESETTINGSSECRETS` |
| `pluginUi` | `INGOT_LOCAL_PLUGINUI` | `REPOSILITE_LOCAL_PLUGINUI` |
| `pluginStyles` | `INGOT_LOCAL_PLUGINSTYLES` | `REPOSILITE_LOCAL_PLUGINSTYLES` |
| `pluginReaders` | `INGOT_LOCAL_PLUGINREADERS` | `REPOSILITE_LOCAL_PLUGINREADERS` |
| `plugins` | `INGOT_LOCAL_PLUGINS` | `REPOSILITE_LOCAL_PLUGINS` |
| `searchEnabled` | `INGOT_LOCAL_SEARCHENABLED` | `REPOSILITE_LOCAL_SEARCHENABLED` |
| `searchEngine` | `INGOT_LOCAL_SEARCHENGINE` | `REPOSILITE_LOCAL_SEARCHENGINE` |
| `debugEnabled` | `INGOT_LOCAL_DEBUGENABLED` | `REPOSILITE_LOCAL_DEBUGENABLED` |

`schemaLockTimeout` is the number of seconds a replica waits for the schema lock before its start fails. It defaults to `300`. The `REPOSILITE_LOCAL_` name is read only when the `INGOT_LOCAL_` name is not set. See [Multi-replica operation](../architecture/multi-replica-operation.md#schema-initialisation).

`databaseMaxLifetime`, `databaseConnectionTimeout` and `databaseKeepalive` are whole numbers of seconds for the database connection pool: the lifetime of a connection, the time a request waits for a free connection, and the interval of the keepalive queries on idle connections. They default to `1800`, `30` and `120`, the values the pool uses without them. A lifetime of `0` means no limit, and a keepalive of `0` turns the keepalive off. They apply to MariaDB, MySQL, PostgreSQL and custom JDBC URLs, and not to SQLite or H2. The `REPOSILITE_LOCAL_` names are read only when the `INGOT_LOCAL_` names are not set. Hikari replaces a lifetime from 1 to 29 seconds, or a negative one, with 1800 seconds. It turns the keepalive off for a value from 1 to 29 seconds, for a negative value, and for a value at or above the lifetime. Hikari logs a warning for each of these changes.

## Deploy target

The deploy target is read once at start. See [Deploy targets](deploy-targets.md) for the values, the precedence and the legacy switch.

| Variable | Default | Meaning |
| --- | --- | --- |
| `INGOT_TARGET` | unset, which means `all` | Deploy target of the instance. `all` serves the dashboard, the API and the repositories. `server` serves the API and the repositories only. `worker` serves only the status probes and the metrics route, and runs the singleton background jobs. An empty value counts as unset. Any other value stops the start. The command line option `--target` and the system property `ingot.target` take precedence over it. |
| `INGOT_BACKGROUND_JOBS` | `true` | On target `server`, `false` stops the instance from starting the cleanup runs, the audit retention purge, the search index rebuild, verify and token sweep, and the search outbox drain, so a worker runs them. Only `true` and `false` are accepted, and `false` on target `all` or `worker` stops the start. A blank value counts as unset. It has no `REPOSILITE_` spelling. The command line option `--background-jobs` and the system property `ingot.background-jobs` take precedence over it. See [Background jobs switch](deploy-targets.md#background-jobs-switch). |
| `INGOT_ALLOW_SHARED_FILESYSTEM` | `false` | `true` lets a worker, or a `server` with the background jobs switch off, start with a repository stored on the local file system. Any other value keeps that refusal. See [Shared state](deploy-targets.md#shared-state). |

## Server variables

The server process reads these variables itself, not the entrypoint.

| Variable | System property | Default | Meaning |
| --- | --- | --- | --- |
| `INGOT_TRUSTED_PROXIES` | `-Dingot.trustedProxies` | unset | Comma-separated IPv4 and IPv6 addresses and CIDR ranges of your reverse proxies, for example `10.0.0.0/8,fd00::/8,192.168.1.5`. When set, the client address header is only read from a connection that comes from one of them, and the client is the rightmost address of that header which is not a trusted proxy. When unset, the header is used exactly as it arrives and the server logs a warning at startup. A malformed entry stops the start with a message that names it. The property wins over the variable. There is no `REPOSILITE_` spelling because Reposilite has no such setting. See [Run behind a reverse proxy](../../set-up/network/run-behind-reverse-proxy.md#trust-your-proxies). |
| `INGOT_FETCH_METADATA` | `-Dingot.fetchMetadata` | `on` | `off` lets a request to the API that comes from another site or a sibling subdomain through when it carries the session or refresh cookie. By default such a request is refused with `403`, unless it is a top-level navigation. The value is matched without regard to case, and any other value keeps the refusal on. The variable wins over the property. There is no `REPOSILITE_` spelling because the cookie sessions are Ingot's own. See [Cross-site requests](../architecture/sessions-and-login.md#cross-site-requests). |

## Command line client variables

The [command line client](../cli.md) reads these variables. It is a separate program, so the server does not read them. Every name is new, so no `REPOSILITE_` spelling exists.

| Variable | Default | Meaning |
| --- | --- | --- |
| `INGOT_URL` | none, required | Base URL of the server. A context path is kept. |
| `INGOT_TOKEN` | none | The token as `name:secret`. The first source of the token. |
| `INGOT_TOKEN_FILE` | none | A file whose first line is the token. Restrict it to its owner. |
| `INGOT_CREDENTIAL_HELPER` | none | A program that prints the token on its first line. It runs without arguments and without a shell. |
| `INGOT_CONTEXT` | the current context of the config file | The context of the config file to select. |
| `INGOT_CONFIG` | `$XDG_CONFIG_HOME/ingot/config.yaml`, then `~/.config/ingot/config.yaml` | The config file to read. |
| `INGOT_CA_CERT` | none | A PEM CA certificate that is trusted in addition to the default store. |
| `INGOT_INSECURE` | `false` | `true` turns off certificate verification, with a warning on every run. |
| `INGOT_OUTPUT` | `text` | `text` or `json`. |
| `INGOT_TIMEOUT` | `30` | Seconds to wait for the server. |

The client also reads two standard variables that carry no `INGOT_` prefix: `NO_COLOR`, which removes the colour of the server output when it is set and not empty, and `XDG_STATE_HOME`, under which the interactive mode keeps its history (`$XDG_STATE_HOME/ingot/history`, else `~/.local/state/ingot/history`).

The order of precedence and the config file are described in [Command line client](../cli.md#order-of-precedence).

## Shutdown variables

The server reads these variables once at start. Both are optional, and with their default the stop sequence is the same as in earlier versions. Each has a `REPOSILITE_` fallback that is read when the `INGOT_` name is unset or empty. A value that is not a whole number of seconds from `0` upwards stops the start, and the message names the variable.

| Variable | Fallback | Default | Meaning |
| --- | --- | --- | --- |
| `INGOT_SHUTDOWN_TIMEOUT` | `REPOSILITE_SHUTDOWN_TIMEOUT` | `0` | Seconds the server waits for requests in flight after it has begun to drain. While it waits, new requests get `503`, except the health and readiness answers under `/api/status/`. `0` keeps the strict stop: the server stops at once, as before. Above `0`, the stop waits up to this many seconds and then stops whatever is still running. |
| `INGOT_SHUTDOWN_DELAY` | `REPOSILITE_SHUTDOWN_DELAY` | `0` | Seconds the instance keeps serving after it has begun to drain and before the drain wait starts. During this time `/api/status/ready` answers `503` with `draining`, so a load balancer can take the instance out of the rotation first. `0` starts the drain wait at once. |

## Request limit variables

The server reads this variable once at start. It is optional, and unset means no limit: every request is answered as in earlier versions.

| Variable | System property | Fallback | Default | Meaning |
| --- | --- | --- | --- | --- |
| `INGOT_HTTP_MAXCONCURRENT` | `-Dingot.http.maxConcurrent` | `REPOSILITE_HTTP_MAXCONCURRENT` | unset | The most requests the server works on at the same time. A request that arrives while this many are in progress is answered at once with `503` and `Retry-After: 1`, without waiting for a free slot. `/api/status/health` and `/api/status/ready` are never refused and do not take a slot. The property wins over the variable, and the `INGOT_` name wins over the fallback. A value that is not a positive whole number, such as `0`, `-1` or `many`, stops the start, and the message names the variable. |

A slot is held until the response is complete, not until the handler returns. An artifact download or an upload therefore holds its slot for its full duration, so size the limit above the number of streams you expect at the same time. Otherwise a legitimate download is refused. See [HTTP API overview](../http-api/http-api.md#overload-answers) for the answer.

## Read-only variables

The switch is off by default, so an installation that does not set it writes as before. `INGOT_READ_ONLY` forces this instance read-only whatever the stored state says. Unset or `false` leaves the stored state in charge, and the state is set on the dashboard or with `POST /api/admin/read-only`. The `REPOSILITE_` name is read when the `INGOT_` name is unset or empty, and the system property `-Dingot.readOnly` is read when neither variable is set. A value other than `true` or `false` stops the start, and the message names the variable. See [Freeze writes for maintenance](../../manage/operate/freeze-writes-for-maintenance.md).

| Variable | Fallback | Property | Default | Meaning |
| --- | --- | --- | --- | --- |
| `INGOT_READ_ONLY` | `REPOSILITE_READ_ONLY` | `-Dingot.readOnly` | unset | `true` refuses writes on this instance with `503` and `Retry-After`, whatever the stored state says, and the toggle answers `409` while it is set. `false` or unset lets the stored state decide, and the stored state is off until someone turns it on. |

## Container variables

The entrypoint of the server image (`/app/entrypoint.sh`) reads these variables.

| Variable | Fallback | Default | Meaning |
| --- | --- | --- | --- |
| `INGOT_OPTS` | `REPOSILITE_OPTS` | empty | Command line parameters for the server, see [Command line parameters](configuration-and-startup.md#command-line-parameters). The value is split at white space. When `INGOT_OPTS` is empty or unset, `REPOSILITE_OPTS` is used. The two are not combined. |
| `INGOT_ARGS` | none | not read | Not an input. The entrypoint assigns its own shell variable of this name from `INGOT_OPTS`, or from `REPOSILITE_OPTS` when `INGOT_OPTS` is empty or unset, and passes it to the server. Setting `INGOT_ARGS` in the environment has no effect. Use `INGOT_OPTS`. |
| `JAVA_OPTS` | none | empty | Options for the JVM, for example `-Xmx1g` or `-Dingot.local.port=9090`. There is no `INGOT_` spelling. |
| `JDK_JAVA_OPTIONS` | none | empty | Options that the JVM reads before `JAVA_OPTS`. The Helm chart writes one entry of it when its `jvm` or `opentelemetry` values are set, and keeps the text that `env` sets. See [Run on Kubernetes](../../set-up/kubernetes/run-on-kubernetes.md#size-the-heap-from-the-memory-limit). |
| `PUID` | none | `977` | User id of the `reposilite` service account. Read only when the container starts as root. |
| `PGID` | none | `977` | Group id of the service account. Read only when the container starts as root. |
| `INGOT_FORCE_CHOWN` | `REPOSILITE_FORCE_CHOWN` | unset | `true` changes the owner of `/app` and `/var/log/reposilite` at every start. Any other value does nothing. Read only when the container starts as root. |
| `INGOT_EXTRA_CA_CERTS` | `REPOSILITE_EXTRA_CA_CERTS` | unset | Directory of PEM files with certificate authorities to trust in addition to the public ones. Every certificate in every file is imported at start into a copy of the JDK trust store under `/tmp`. An invalid value stops the start with exit code 1 and one line that names the variable. See [Trust a private certificate authority](../../set-up/deploy/install-with-docker.md#trust-a-private-certificate-authority). |

Behavior of the entrypoint:

| Case | Behavior |
| --- | --- |
| No `--working-directory` or `-wd` in the options | `--working-directory=/app/data` is added in front of the options. |
| Container starts as a user other than root | `PUID`, `PGID` and `INGOT_FORCE_CHOWN` are not read. The server starts as that user. |
| Container starts as root | The `reposilite` account is set to `PUID` and `PGID`. Then the data directory owner is compared with these ids. When they differ, or when `INGOT_FORCE_CHOWN` is `true`, `/app` and `/var/log/reposilite` are changed to the service account. A warning about the changed owner is printed when the data directory owner differs. The server then runs as `reposilite`. |
| Log files | The entrypoint sets `-Dtinylog.writerFile.file=/var/log/reposilite/log_{date}.txt` and `-Dtinylog.writerFile.latest=/var/log/reposilite/latest.log`. With `INGOT_LOG_FILE=false` no file is written there. See [Logging](#logging). |

The Compose files in the repository read `PORT`, `MEMORY`, `JAVA_COMPOSE_OPTS` and `INGOT_COMPOSE_OPTS` from a `.env` file and build `JAVA_OPTS` and `INGOT_OPTS` from them. These four names are Compose variables. The server does not read them.

## Security header variables

The server adds security headers to its responses. Two of them can be changed. The variables are read once when the server starts. Each has a system property as an alternative, used when the variable is unset.

| Variable | System property | Default | Meaning |
| --- | --- | --- | --- |
| `INGOT_REPOSITORY_SANDBOX` | `ingot.repository.sandbox` | `true` | Repository files and the generated directory index are served with `Content-Security-Policy: sandbox`, so a browser runs an uploaded page without the origin of the dashboard. `false` leaves them without this header. The value is matched without regard to case, any other value keeps the sandbox. |
| `INGOT_HSTS_MAX_AGE` | `ingot.hsts.maxAge` | unset | A positive number of seconds turns on `Strict-Transport-Security: max-age=<seconds>`. The header is sent only on HTTPS requests, that is a request over TLS served by Ingot or a request with `X-Forwarded-Proto: https`. With trusted proxies configured, that header counts only when the request comes from one of them, see [Trust your proxies](../../set-up/network/run-behind-reverse-proxy.md#trust-your-proxies). Unset, zero or a value that is not a number sends no header. |

The complete list of headers is in [Security headers](../architecture/security-headers.md).

## Dashboard image variables

The separate dashboard image (`ghcr.io/onelitefeathernet/ingot-dashboard`) reads these variables when its container starts.

| Variable | Default | Meaning |
| --- | --- | --- |
| `INGOT_BACKEND` | `http://ingot-backend:8080` | Address of the Ingot server, an absolute `http` or `https` URL. The dashboard container proxies everything that is not its own content to it. |
| `INGOT_BASE_PATH` | `/` | Path the dashboard is served under, such as `/ingot/`. Read at run time. |
| `INGOT_MAX_UPLOAD_SIZE` | `1024m` | Largest request body that the dashboard container accepts. |
| `INGOT_RESOLVER` | not set | Not used any more. A value that is set is accepted and ignored. |

The image has no build argument for the base path, so one image serves any base path.

## Cluster bus variables

The cluster plugin reads these settings at start. Without `INGOT_CLUSTER_URL` or its fallback, none of them has an effect. See [Configure the cluster bus](../../set-up/cluster/configure-cluster-bus.md).

| Variable | Fallback | Default | Meaning |
| --- | --- | --- | --- |
| `INGOT_CLUSTER_URL` | `REPOSILITE_CLUSTER_URL`, and the system property `ingot.cluster.url` wins over both | unset, bus off | Bus URL with one of the schemes `nats`, `tls`, `redis`, `rediss`, `valkey`, `valkeys`, `database`. Any other scheme stops the start. `database:` uses the instance database and is refused on SQLite and H2, which keeps the instance running without the bus. |
| `INGOT_CLUSTER_PASSWORD` | `REPOSILITE_CLUSTER_PASSWORD` | unset | Password for the bus when the URL carries none. A password in the URL wins. |
| `INGOT_CLUSTER_CREDENTIALS` | system property `ingot.cluster.credentials`, which wins | unset | Path to a NATS `.creds` file for brokers in operator mode. Used with `nats` and `tls` only. |
| `INGOT_CLUSTER_INSTANCE_ID` | system property `ingot.cluster.instance`, which wins | host name | Identifier of this replica in the bus and in the status output. |
| `INGOT_CLUSTER_CONSOLE` | none | `true` when a bus is configured, `false` on the `database` transport | `false` turns off the forwarding of live console log lines between replicas. `true` turns it on, which the `database` transport needs explicitly. |
| `INGOT_CLUSTER_POLL_INTERVAL_MS` | none | `1000` | Poll interval of the `database` transport in milliseconds. Values below 200 are raised to 200 with one warning. Other transports ignore it. |
| `INGOT_CLUSTER_FAILURES` | none | `false` | `true` aggregates recorded failures across replicas. |

Boolean variables accept `true`, `false`, `1`, `0`, `on`, `off`, `yes` and `no`, in any case. Credentials are never printed. The log shows the URL with the credentials replaced by `REDACTED`.

## Audit sink variables

The audit plugin reads these variables at start. Without either of them the sink writes nothing and starts no thread. See [JSON lines sink](../identity/audit-events.md#json-lines-sink) for the line format and [Forward audit events to a SIEM](../../manage/monitor/forward-audit-events-to-a-siem.md) for a setup.

| Variable | Fallback | Default | Meaning |
| --- | --- | --- | --- |
| `INGOT_AUDIT_SINK_STDOUT` | `REPOSILITE_AUDIT_SINK_STDOUT` | `false` | `true` writes every audit event as a JSON line to standard output. Any other value leaves it off. |
| `INGOT_AUDIT_SINK_FILE` | `REPOSILITE_AUDIT_SINK_FILE` | unset, no file | Path of the file the JSON lines are appended to. A relative path is resolved against the working directory. A blank value means no file. |

Both can be set at once. When a variable is set under both names, the `INGOT_` name is used. For the standard output switch, `true` in any case turns it on, and every other value turns it off.

## Decision log variables

The decision log keeps one audit row for each denied check, each write decision and each refused admin operation, so that a review can name the credential and the rule behind it. Allowed reads are not recorded. The rows use the actions `AUTHORIZATION_DENIED` and `AUTHORIZATION_WRITE`, see [Audit events](../identity/audit-events.md#authorization-decisions).

| Variable | Fallback | Default | Meaning |
| --- | --- | --- | --- |
| `INGOT_DECISION_LOG` | `REPOSILITE_DECISION_LOG` | `off` | `off` records no decisions. `async` queues each record for a background writer, so the request is never delayed by the writer; when the queue is full the record is dropped and counted, and the drop is logged as a warning at most once a minute. `sync` stores each record before the answer is sent, and a record that cannot be stored refuses the request with 503 and applies no decision. `async` and `off` never fail a request. An unset, blank or unknown value is `off`. |

The variable is read when the access token plugin starts, so a change takes effect after a restart. Records hold names and rule identifiers, never a token secret. Retention is the one of the audit log, see [Retention](../identity/audit-events.md#retention).

## Login variables

The server reads this variable when it starts, so a change needs a restart. The switch has no effect on the admin page. See [Account throttle](../settings/login-providers.md#account-throttle) for the delays and their thresholds.

| Variable | Fallback | Default | Meaning |
| --- | --- | --- | --- |
| `INGOT_LOGIN_ACCOUNT_THROTTLE` | `REPOSILITE_LOGIN_ACCOUNT_THROTTLE` | `false` | `true` in any case turns on the account throttle, which delays guesses against one user name from addresses that name has not signed in from. Any other value, including blank, leaves it off. The `INGOT_` name is used when it is not blank. While it is on, the per-address counter of `authentication.bruteForceProtection` for Basic and token attempts is kept in the login tables too, so replicas count together. |

## Identity variables

The guard of external references decides whether linking a team to a provider group needs the admin area `ingot.admin.idp`, see [Map provider groups to teams](../../configure/authentication/map-provider-groups-to-teams.md#the-external-reference-of-a-team).

| Environment variable | Legacy environment variable | Default | Meaning |
| --- | --- | --- | --- |
| `INGOT_IDENTITY_IDP_GUARD` | `REPOSILITE_IDENTITY_IDP_GUARD` | `enforce` | `enforce` refuses a write that links, changes or clears a team's external reference without `ingot.admin.idp` or `ingot.admin.*` (or without the rights of the team), and a settings write of the `login` or the `authentication` domain that changes an identity field without `ingot.admin.idp`, with 403. In `warn`, a settings write of these domains is recorded as `IDP_SETTINGS_UNGUARDED` with outcome `allowed`, in addition to the audit event of team links. `warn` is a temporary fallback for automation that is not yet granted the right: the write proceeds, is audited as `EXTERNAL_REF_UNGUARDED`, and logs a warning. `off` turns the check and the audit event off. The `INGOT_` name wins when both are set. A value other than these three stops the start, and the message names the variable. |

## Cleanup variables

The cleanup plugin reads this variable at start. See [Cleanup policies](../repositories/cleanup-policies.md#schedule) for what it changes.

| Variable | Fallback | Default | Meaning |
| --- | --- | --- | --- |
| `INGOT_CLEANUP_CATCHUP` | `REPOSILITE_CLEANUP_CATCHUP` | `false` | `true` in any case makes up a scheduled cleanup run that an instance was too late for, at the first check within six hours of its scheduled time, once per UTC day. Any other value, including `yes`, leaves it off, so a missed run is skipped as before. |

## Names that do not follow the rule

These settings are read directly. They do not accept the `INGOT_LOCAL_` prefix, and most of them do not accept an `INGOT_` spelling at all.

### Prometheus plugin

The `prometheus` plugin (module `reposilite-plugins/prometheus-plugin`) reads the `INGOT_PROMETHEUS_` environment variable first, then a system property, then the `REPOSILITE_PROMETHEUS_` environment variable. The first value that is set wins. Existing deployments that set only the `REPOSILITE_` names keep working.

| Environment variable | Legacy environment variable | System property | Default | Meaning |
| --- | --- | --- | --- | --- |
| `INGOT_PROMETHEUS_PATH` | `REPOSILITE_PROMETHEUS_PATH` | `reposilite.prometheus.path` | `/metrics` | Path of the metrics endpoint. |
| `INGOT_PROMETHEUS_USER` | `REPOSILITE_PROMETHEUS_USER` | `reposilite.prometheus.user` | none | User name for the metrics endpoint. Required: without it the plugin throws `Prometheus user is not defined`. |
| `INGOT_PROMETHEUS_PASSWORD` | `REPOSILITE_PROMETHEUS_PASSWORD` | `reposilite.prometheus.password` | none | Password for the metrics endpoint. Required: without it the plugin throws `Prometheus password is not defined`. |
| `INGOT_PROMETHEUS_JVM_METRICS` | `REPOSILITE_PROMETHEUS_JVM_METRICS` | `reposilite.prometheus.jvm_metrics` | `true` | Set to `false` to leave the JVM series out of the metrics endpoint. Any other value keeps them, so a typo never removes series. |

The JVM series come from the Prometheus client library and are registered unless the switch above is `false`. They fall into these families, named by their prefix: memory (`jvm_memory_`, `jvm_buffer_pool_`), garbage collection (`jvm_gc_`), threads (`jvm_threads_`), class loading (`jvm_classes_`) and process (`process_`). The exact names depend on the library version. The application series, including `ingot_http_server_request_duration_seconds`, are registered either way.

#### Metrics switch

The image ships the plugin as `prometheus-plugin.jar` in `/app/bundled-plugins/`, outside the data volume. It is loaded only when the switch is on.

| Environment variable | Legacy environment variable | Default | Meaning |
| --- | --- | --- | --- |
| `INGOT_METRICS_ENABLED` | `REPOSILITE_METRICS_ENABLED` | unset (off) | `true` loads the bundled plugin. When `INGOT_METRICS_ENABLED` is set, it decides on its own and the legacy name is ignored. |

With the switch on and no user or password, start-up fails with the message above, as it does for an installed plugin without credentials. A `prometheus-plugin.jar` in the plugins directory with the same plugin id takes precedence: the bundled copy is then not loaded. The directory can be changed with the JVM property `ingot.bundledPlugins`, which is meant for tests and unusual images.

### Nexus import variables

The image also ships `nexus-import-plugin.jar`, the Nexus Repository 3 importer, in `/app/bundled-plugins/`. It is off until `INGOT_NEXUS_IMPORT_ENABLED` is `true`. Each variable below falls back to its `REPOSILITE_NEXUS_IMPORT_` spelling when the `INGOT_` name is unset, and the `INGOT_` name wins when it is set. An invalid value stops the plugin at start and the message names the variable.

| Environment variable | Legacy environment variable | Default | Meaning |
| --- | --- | --- | --- |
| `INGOT_NEXUS_IMPORT_ENABLED` | `REPOSILITE_NEXUS_IMPORT_ENABLED` | unset (off) | `true` loads the importer. Off, no route exists and no table is created. |
| `INGOT_NEXUS_IMPORT_CONCURRENCY` | `REPOSILITE_NEXUS_IMPORT_CONCURRENCY` | `4` (1 to 16) | Files in flight per job. |
| `INGOT_NEXUS_IMPORT_MAX_REQUESTS_PER_SECOND` | `REPOSILITE_NEXUS_IMPORT_MAX_REQUESTS_PER_SECOND` | `5` (1 to 100) | Requests to Nexus per second per job, listing and downloads together. |
| `INGOT_NEXUS_IMPORT_AUDIT` | `REPOSILITE_NEXUS_IMPORT_AUDIT` | `per-file` | `per-file` writes one deploy event per file with the actor `migration`. `summary` writes only the run event. |
| `INGOT_NEXUS_IMPORT_ALLOWED_HOSTS` | `REPOSILITE_NEXUS_IMPORT_ALLOWED_HOSTS` | unset (any host) | Comma-separated host names a Nexus connection may point at. |

There is no variable that turns off certificate verification. Nexus certificates are checked against the JVM trust store, and private certificate authorities belong there, see [Sonatype Nexus importer](../../set-up/migrate/import-from-other-repository-managers.md#sonatype-nexus-importer).

### OpenSearch search backend

The image also ships `opensearch-plugin.jar`, the OpenSearch search backend, in `/app/bundled-plugins/`. It is loaded only when `INGOT_OPENSEARCH_ENABLED` is `true`. Off, nothing is loaded and no connection is made. Each variable below falls back to its `REPOSILITE_OPENSEARCH_` spelling when the `INGOT_` name is unset or blank, and the `INGOT_` name wins when it is set. The switch is the exception: the `REPOSILITE_` spelling is read only when `INGOT_OPENSEARCH_ENABLED` is absent, so an empty value keeps the plugin off. A refused value makes the backend report `OPEN_FAILED` with a message that names the variable, and the server keeps running. The rules, the index layout and the security obligations are in the [OpenSearch search backend](../settings/opensearch-search-backend.md) reference.

| Environment variable | Legacy environment variable | Default | Range or values | Meaning |
| --- | --- | --- | --- | --- |
| `INGOT_OPENSEARCH_ENABLED` | `REPOSILITE_OPENSEARCH_ENABLED` | `false` | `true` in any case | The bundled switch. Only the value `true` turns the plugin on. |
| `INGOT_OPENSEARCH_URLS` | `REPOSILITE_OPENSEARCH_URLS` | none | Comma-separated `https` URLs | Cluster URLs. Required when the plugin is on. `http` needs the next switch. |
| `INGOT_OPENSEARCH_ALLOW_HTTP` | `REPOSILITE_OPENSEARCH_ALLOW_HTTP` | `false` | `true` or `false` | Accepts `http` URLs. Any other value is refused. |
| `INGOT_OPENSEARCH_INDEX` | `REPOSILITE_OPENSEARCH_INDEX` | `ingot-artifacts` | 1 to 64 characters, lower case letters, digits, `-` and `_`, starting with a letter or digit | Prefix of the alias and of the physical index `<prefix>-v1`. |
| `INGOT_OPENSEARCH_USERNAME` | `REPOSILITE_OPENSEARCH_USERNAME` | none | Text | User of basic authentication. Needs a password. |
| `INGOT_OPENSEARCH_PASSWORD` | `REPOSILITE_OPENSEARCH_PASSWORD` | none | Text | Password. Needs a username. Wins over the file variable. |
| `INGOT_OPENSEARCH_PASSWORD_FILE` | `REPOSILITE_OPENSEARCH_PASSWORD_FILE` | none | Path of a file | Reads the password from the file, without the line break at its end. Used when the plain password is not set. |
| `INGOT_OPENSEARCH_BULK_SIZE` | `REPOSILITE_OPENSEARCH_BULK_SIZE` | `500` | 1 to 5000 | Actions per bulk request. |
| `INGOT_OPENSEARCH_TIMEOUT_SECONDS` | `REPOSILITE_OPENSEARCH_TIMEOUT_SECONDS` | `30` | 1 to 300 | Timeout of one request, in seconds. |
| `INGOT_OPENSEARCH_REPLICAS` | `REPOSILITE_OPENSEARCH_REPLICAS` | `1` | 0 to 10 | Replicas of the index, set when the index is created. |

The search backend is chosen with `searchEngine`, which is `INGOT_LOCAL_SEARCHENGINE` and is set to `opensearch` only after the plugin is on. See [Choose a search backend](../../configure/search/choose-a-search-backend.md).

### Elasticsearch search backend

The Elasticsearch plugin is not part of the image. Its jar, `elasticsearch-plugin.jar`, is installed in the plugins directory, as described in [Install a plugin](../../manage/plugins/install-a-plugin.md), and the jar is its switch. There is no `ENABLED` variable. Each variable below falls back to its `REPOSILITE_ELASTICSEARCH_` spelling when the `INGOT_` name is unset or blank, and the `INGOT_` name wins when it is set. A refused value makes the backend report `OPEN_FAILED` with a message that names the variable, and the server keeps running. The rules, the privileges of the API key and the security obligations are in the [Elasticsearch search backend](../settings/elasticsearch-search-backend.md) reference.

| Environment variable | Legacy environment variable | Default | Range or values | Meaning |
| --- | --- | --- | --- | --- |
| `INGOT_ELASTICSEARCH_URLS` | `REPOSILITE_ELASTICSEARCH_URLS` | none | Comma-separated `https` URLs | Cluster URLs. Required when the backend is selected. `http` needs the next switch. |
| `INGOT_ELASTICSEARCH_ALLOW_HTTP` | `REPOSILITE_ELASTICSEARCH_ALLOW_HTTP` | `false` | `true` or `false` | Accepts `http` URLs. Any other value is refused. |
| `INGOT_ELASTICSEARCH_API_KEY` | `REPOSILITE_ELASTICSEARCH_API_KEY` | none | Encoded API key | The API key of the cluster. Wins over the file variable and cannot be combined with a user name. |
| `INGOT_ELASTICSEARCH_API_KEY_FILE` | `REPOSILITE_ELASTICSEARCH_API_KEY_FILE` | none | Path of a file | Reads the API key from the file, without the line break at its end. Used when the plain key is not set. |
| `INGOT_ELASTICSEARCH_INDEX` | `REPOSILITE_ELASTICSEARCH_INDEX` | `ingot-artifacts` | 1 to 64 characters, lower case letters, digits, `-` and `_`, starting with a letter or digit | Prefix of the alias and of the physical index `<prefix>-v1`. |
| `INGOT_ELASTICSEARCH_USERNAME` | `REPOSILITE_ELASTICSEARCH_USERNAME` | none | Text | User of basic authentication. Needs a password. Refused together with an API key. |
| `INGOT_ELASTICSEARCH_PASSWORD` | `REPOSILITE_ELASTICSEARCH_PASSWORD` | none | Text | Password. Needs a username. Wins over the file variable. |
| `INGOT_ELASTICSEARCH_PASSWORD_FILE` | `REPOSILITE_ELASTICSEARCH_PASSWORD_FILE` | none | Path of a file | Reads the password from the file, without the line break at its end. Used when the plain password is not set. |
| `INGOT_ELASTICSEARCH_BULK_SIZE` | `REPOSILITE_ELASTICSEARCH_BULK_SIZE` | `500` | 1 to 5000 | Actions per bulk request. |
| `INGOT_ELASTICSEARCH_TIMEOUT_SECONDS` | `REPOSILITE_ELASTICSEARCH_TIMEOUT_SECONDS` | `30` | 1 to 300 | Timeout of one request, in seconds. |
| `INGOT_ELASTICSEARCH_REPLICAS` | `REPOSILITE_ELASTICSEARCH_REPLICAS` | `1` | 0 to 10 | Replicas of the index, set when the index is created. |

The search backend is chosen with `searchEngine`, which is `INGOT_LOCAL_SEARCHENGINE` and is set to `elasticsearch` only after the jar is installed. See [Choose a search backend](../../configure/search/choose-a-search-backend.md).

### Logging

Each variable reads its `INGOT_` name first and falls back to its `REPOSILITE_` spelling when the first is unset or blank. With none of them set, the console and the log files are the same as before. A value that is not accepted stops the start with a message that names the variable.

| Variable | Legacy | Default | Accepted values | Effect |
| --- | --- | --- | --- | --- |
| `INGOT_LOG_FILE` | `REPOSILITE_LOG_FILE` | `true` | `true` or `false` | `false` stops the rolling log file, so no file is created or written. The console still shows every line. Use it with a read-only root filesystem and no volume for the logs. |
| `INGOT_LOG_FORMAT` | `REPOSILITE_LOG_FORMAT` | `text` | `text` or `json` | `json` writes one JSON object per console line with `time`, `level` and `message`, and `trace_id` and `span_id` while a span is active. The log files stay in text form. See [Monitor status and failures](../../manage/monitor/monitor-status-and-failures.md#structured-console-output). |
| `INGOT_LOG_LEVEL` | `REPOSILITE_LOG_LEVEL` | `INFO` | `FATAL`, `ERROR`, `WARN`, `INFO`, `DEBUG` or `TRACE` | The console threshold. The `--level` flag wins over it. |
| `INGOT_LOG_LEVELS` | `REPOSILITE_LOG_LEVELS` | none | Comma-separated `package=level` pairs, with `trace`, `debug`, `info`, `warn` or `error` | Level of the named package and its sub-packages, for messages that come through SLF4J from that package. Packages that are not listed keep the levels of `tinylog.properties`. Ingot's own console lines have no package of their own in the log, so they follow `INGOT_LOG_LEVEL`. |
| `INGOT_ACCESS_LOG` | `REPOSILITE_ACCESS_LOG` | `false` | `true` | `true` writes one INFO line per request: method, path without the query string, status, duration in milliseconds, response size in bytes when the response has a `Content-Length`, client address and user. The line never holds the query string, the `Authorization` header or a cookie. Any other value keeps it off. |

### Plugin store

The plugin store installs plugins from a catalogue in a Maven repository. Nothing is downloaded and no connection is made unless `INGOT_PLUGINS` or the local key `plugins` selects a plugin. A plugin jar that the operator places in the plugins directory keeps working unchanged and wins over a store plugin with the same id. Each variable below falls back to its `REPOSILITE_` spelling when the `INGOT_` name is unset or blank.

| Environment variable | Legacy environment variable | Default | Range or values | Meaning |
| --- | --- | --- | --- | --- |
| `INGOT_PLUGINS` | `REPOSILITE_PLUGINS` | none | Comma-separated `groupId:artifactId:version` | Plugins to install. Joined with the local key `plugins`, and an entry named by both is loaded once. One malformed entry refuses the whole list of its variable, and the message names the variable and the entry. |
| `INGOT_PLUGIN_SOURCES` | `REPOSILITE_PLUGIN_SOURCES` | none | Comma-separated `https` base URLs | Maven repositories that hold `ingot-plugin-catalogue.json`, asked in this order. The first source that lists a plugin provides it. A plain `http` address is refused and not used. |
| `INGOT_PLUGIN_TRUSTED_KEYS` | `REPOSILITE_PLUGIN_TRUSTED_KEYS` | none | Path of an ASCII-armoured OpenPGP key file, or of a directory of such files | Keys whose signatures are accepted for the catalogue and for every jar. Read once at start. A store source without a trusted key is not used. |
| `INGOT_PLUGIN_ALLOW_UNSIGNED` | `REPOSILITE_PLUGIN_ALLOW_UNSIGNED` | `false` | `true` | Loads an unsigned catalogue or jar. Such a plugin is marked as `UNVERIFIED`, and the server logs a warning at every start. Only the value `true` turns it on. |
| `INGOT_PLUGIN_STORE_DISABLED` | `REPOSILITE_PLUGIN_STORE_DISABLED` | `false` | `true` | Recovery switch. Skips the store for one start, so that an operator can reach the dashboard and remove a plugin. It is not a normal setting. |

A store plugin whose id is also held by a jar in the plugins directory is reported as `SHADOWED`. A store plugin replaces a bundled jar with the same id, and the bundled jar is then skipped. A plugin that cannot be downloaded, verified or loaded is skipped with its reason, and the server starts.

### Meilisearch search backend

The Meilisearch backend is not part of the image. Its jar `meilisearch-plugin.jar` is loaded from the plugins directory, and it is selected with `searchEngine` set to `meilisearch`. Each variable falls back to its `REPOSILITE_MEILISEARCH_` spelling when the `INGOT_` name is unset or blank. The rules, the named exceptions and the operator obligations are in the [Meilisearch search backend](../settings/meilisearch-search-backend.md) reference.

| Variable | Default | Allowed values | Meaning |
|---|---|---|---|
| `INGOT_MEILISEARCH_URL` | none | an `https` URL | Base URL of the server. Required when selected. |
| `INGOT_MEILISEARCH_ALLOW_HTTP` | `false` | `true` or `false` | Accepts an `http` URL. Logged at every start. |
| `INGOT_MEILISEARCH_API_KEY` | none | text | API key, sent only in the `Authorization` header. |
| `INGOT_MEILISEARCH_API_KEY_FILE` | none | a readable file | File holding the key. The plain variable wins. |
| `INGOT_MEILISEARCH_INDEX` | `ingot-artifacts` | 1 to 64 letters, digits, `-` or `_` | Index uid. |
| `INGOT_MEILISEARCH_TIMEOUT_SECONDS` | `30` | 1 to 300 | Timeout of one request. |
| `INGOT_MEILISEARCH_TASK_WAIT_SECONDS` | `20` | 1 to 60 | Bound of the wait for the tasks of one batch. |
| `INGOT_MEILISEARCH_BATCH_SIZE` | `1000` | 1 to 10 000 | Documents per request. |
| `INGOT_MEILISEARCH_AGGREGATE_SORT_LIMIT` | `100000` | 1 to 1 000 000 | Files read for a group sort by modification or size. |

### Support bundle switch

The system information page and the support bundle are on by default, because both are read-only and need the console area. A support bundle lists what the instance runs on and never holds a secret, see [Collect a support bundle](../../manage/operate/collect-a-support-bundle.md).

| Environment variable | Legacy environment variable | Default | Meaning |
| --- | --- | --- | --- |
| `INGOT_SUPPORT_BUNDLE_ENABLED` | `REPOSILITE_SUPPORT_BUNDLE_ENABLED` | unset (on) | `false` turns off `/api/admin/support/system-info` and `/api/admin/support/bundle`, which then answer `404`, and hides the two pages. `true` or unset keeps them on. The `INGOT_` name wins when both are set, and the system property `-Dingot.supportBundle.enabled` is read when neither variable is set. A value other than `true` or `false` stops the start, and the message names the variable. |

### S3 upload variable

| Variable | Fallback | Default | Meaning |
| --- | --- | --- | --- |
| `INGOT_S3_BUFFER_TO_DISK` | `REPOSILITE_S3_BUFFER_TO_DISK`, read when the `INGOT_` variable is not set | `false` | `true` writes every S3 upload to a temporary file before it is sent, as before large uploads were streamed. `false` streams uploads as multipart uploads above 8 MiB. Read once at start, for every S3 repository of the instance. Any value other than `true` or `false`, in any case, stops the start with a message that names the variable. See [Large uploads](../../set-up/cluster/use-s3-storage.md#large-uploads). |

### S3 presigned redirect variables

| Variable | Fallback | Default | Meaning |
| --- | --- | --- | --- |
| `INGOT_S3_PRESIGNED_REDIRECTS` | `REPOSILITE_S3_PRESIGNED_REDIRECTS`, read when the `INGOT_` variable is not set | `false` | `true` answers a cacheable `GET` of a public S3 file with `302 Found` and a presigned `Location`, so the bucket serves the bytes. Only files of `PUBLIC` repositories that no credentialed mirror serves are redirected. Read once at start. Any value other than `true` or `false`, in any case, stops the start with a message that names the variable. See [Presigned redirects](../../set-up/cluster/use-s3-storage.md#presigned-redirects). |
| `INGOT_S3_PRESIGN_TTL_SECONDS` | `REPOSILITE_S3_PRESIGN_TTL_SECONDS`, read when the `INGOT_` variable is not set | `300` | The lifetime of a presigned URL in seconds, from 60 to 3600. The `max-age` of the redirect is half of it or `maxAge`, whichever is smaller. A value outside the range, or not a whole number, stops the start with a message that names the variable. |
| `INGOT_S3_PRESIGN_ENDPOINT` | `REPOSILITE_S3_PRESIGN_ENDPOINT`, read when the `INGOT_` variable is not set | empty | The address in the presigned URL, for a bucket that clients reach under another name than Ingot does. Empty means the configured S3 `endpoint`. |

### CDN purge variables

The purge webhook is an optional plugin, not part of the image. Install its jar in the plugins directory to use these variables.

| Variable | Fallback | Default | Meaning |
| --- | --- | --- | --- |
| `INGOT_CDN_PURGE_URL` | `REPOSILITE_CDN_PURGE_URL`, read when the `INGOT_` variable is not set | empty | The endpoint that receives one `POST` per deploy or delete, with the body `{"urls": ["<public url>"]}`. Empty means the plugin sends nothing. |
| `INGOT_CDN_PURGE_BASE_URL` | `REPOSILITE_CDN_PURGE_BASE_URL`, read when the `INGOT_` variable is not set | empty | The public address of the instance, from which the purged URLs are built. Required when `INGOT_CDN_PURGE_URL` is set. Without it the plugin does not start, and the message names this variable. |
| `INGOT_CDN_PURGE_TOKEN` | `REPOSILITE_CDN_PURGE_TOKEN`, read when the `INGOT_` variable is not set | empty | A secret. When set, every purge request carries `Authorization: Bearer` with this token. It is never written to the log. |

### S3 storage system properties

These are JVM system properties. There is no environment variable form. Pass them in `JAVA_OPTS`, for example `JAVA_OPTS=-Dreposilite.s3.pathStyleAccessEnabled=true`. Set them before the server starts. Only the exact value `true` turns a property on.

| System property | Default | Meaning |
| --- | --- | --- |
| `reposilite.s3.pathStyleAccessEnabled` | `false` | Uses path-style S3 addresses (`https://host/bucket/key`). Needed by many S3-compatible servers. |
| `reposilite.s3.use-s3-v4-signer` | `false` | Signs requests with the AWS S3 V4 signer. |
| `reposilite.s3.skip-bucket-creation` | `false` | Does not create the bucket when it does not exist. |

The S3 client also reads the standard `AWS_REGION` environment variable when a repository sets no `region`. See [Storage providers](../repositories/storage-providers.md).

### Azure Blob storage variables

These are optional. A repository setting always wins, and the variable is read only for a field the repository leaves blank. Secrets are
not read from the environment: the account key, the SAS token and the connection string stay in the repository settings. See
[Storage providers](../repositories/storage-providers.md).

| Variable | Fallback | Default | Meaning |
| --- | --- | --- | --- |
| `INGOT_AZURE_BLOB_ACCOUNT_NAME` | `REPOSILITE_AZURE_BLOB_ACCOUNT_NAME`, read when the `INGOT_` variable is not set or blank | empty | The storage account of an `azure-blob` repository whose `accountName` is blank. |
| `INGOT_AZURE_BLOB_ENDPOINT` | `REPOSILITE_AZURE_BLOB_ENDPOINT`, read when the `INGOT_` variable is not set or blank | empty | The blob endpoint of an `azure-blob` repository whose `endpoint` is blank, for example Azurite or a sovereign cloud. Empty means `https://<accountName>.blob.core.windows.net`. |

### Google Cloud Storage variables

This is the process-wide switch of the optional `gcs-storage` plugin, which exists for the emulator tests. This release does not read it: the plugin refuses the `endpoint` key of a `gcs` repository in every installation, whatever this variable holds. See [Google Cloud Storage provider](../repositories/storage-providers.md#google-cloud-storage-provider).

| Variable | Fallback | Default | Meaning |
| --- | --- | --- | --- |
| `INGOT_GCS_ALLOW_EMULATOR_ENDPOINT` | `REPOSILITE_GCS_ALLOW_EMULATOR_ENDPOINT`, read when the `INGOT_` variable is not set or blank | `false` | Accepts `true` or `false`. `true` would allow the `endpoint` key of a `gcs` repository, which points at an emulator. Any other value keeps every `gcs` repository from loading, and the failure names the variable. |

### Proxy upstream status

Read once at startup, in this order: the system property `ingot.proxy.upstreamStatus`, the environment variable `INGOT_PROXY_UPSTREAM_STATUS`, the system property `reposilite.proxy.upstreamStatus`, the environment variable `REPOSILITE_PROXY_UPSTREAM_STATUS`. The first one that is set wins. It is not a local configuration key, so it has no `INGOT_LOCAL_` form.

| Value | Meaning |
| --- | --- |
| `legacy` (default) | A proxy repository answers upstream failures with the statuses Reposilite always used. Existing Maven and Gradle clients keep working unchanged. |
| `strict` | A proxy answers `504` when the upstream times out, `502` when it is unreachable, answers an error status other than `404` or `410`, or answers an HTML page, and `404` when the upstream answers `404` or `410`. |

The value is compared without regard to case. Any other value stops the startup with a message that names `INGOT_PROXY_UPSTREAM_STATUS`. See [Create proxy repositories](../../configure/repositories/create-proxy-repositories.md#choose-the-status-for-upstream-failures).

### Mirror environment proxy

Read once at startup. `INGOT_HTTP_USE_ENV_PROXY` is the switch. When it is `true` in any case, a mirror without an `httpProxy` value takes its outgoing proxy from the environment: `HTTPS_PROXY` for an `https` URL and `HTTP_PROXY` for an `http` URL. The variable names are read in upper case first and in lower case second. `REPOSILITE_HTTP_USE_ENV_PROXY` is read when `INGOT_HTTP_USE_ENV_PROXY` is not set. Any value other than `true` leaves the switch off, and the default is off.

| Rule | Behavior |
| --- | --- |
| `httpProxy` | A per-mirror `httpProxy` value wins, and the environment is not consulted for that mirror. |
| `NO_PROXY` | A comma-separated list. A host named exactly is reached directly, a name with a leading dot such as `.svc` matches every host below that domain, and `*` matches every host. |
| Credentials | A proxy value with a user name or a password is refused. The mirror request then fails with a message that names the variable. Ingot never writes the value or the credentials to the log. Set `httpProxy` on the mirror when the proxy needs a login. |
| Other URLs | Only mirror clients read the switch. S3, OIDC and the update check do not. |

The JVM system properties such as `https.proxyHost` in `JAVA_OPTS` still apply to all outgoing connections whatever the switch says. The JDK does not read `HTTPS_PROXY` or `HTTP_PROXY` by itself, so the switch is the only way to take them into account. See [Run on Kubernetes](../../set-up/kubernetes/run-on-kubernetes.md#route-mirror-traffic-through-an-egress-proxy).

### Upload checksum policy

Read once at startup. `INGOT_UPLOAD_CHECKSUM_POLICY` sets the policy that a hosted repository uses for an uploaded checksum file that does not match the artifact stored before it. `REPOSILITE_UPLOAD_CHECKSUM_POLICY` is read when the `INGOT_` name is not set. The system property `ingot.uploadChecksumPolicy` is the last source. A repository with its own `uploadChecksumPolicy` ignores all three. The values are `ignore`, `warn` and `reject`, in any letter case, and the default is `ignore`, which stores every file as before. Any other value stops the start with a message that names the variable.

| Value | Behavior |
| --- | --- |
| `ignore` | The checksum file is stored without a check. |
| `warn` | The checksum file is stored, and the mismatch is logged and recorded in the audit log. |
| `reject` | The checksum file is refused with `400`, nothing is stored for it, and the refusal is recorded in the audit log. |

The check only compares a checksum file with an artifact that is already stored. See [Verify uploaded checksums](../../configure/repositories/verify-uploaded-checksums.md).

### Maven cache control

Read once at startup from `INGOT_MAVEN_CACHE_PRIVATE_AS_PUBLIC`, or from the legacy `REPOSILITE_MAVEN_CACHE_PRIVATE_AS_PUBLIC` when the `INGOT_` name is not set. It is not a local configuration key, so it has no `INGOT_LOCAL_` form.

| Value | Meaning |
| --- | --- |
| `false` (default) | A file of a `HIDDEN` or `PRIVATE` repository, or of a group that reaches one, and a file that reaches a remote mirror with `authorization`, is answered with `Cache-Control: private`. A shared cache does not store it. |
| `true` | Those answers are answered with `Cache-Control: public` again, as before, the answers of credentialed mirrors included. Use it only when the cache in front of Ingot may hold access-controlled files for other clients. |

The value is compared without regard to case, and an empty value counts as not set. Any other value stops the startup with a message that names `INGOT_MAVEN_CACHE_PRIVATE_AS_PUBLIC`. See [Visibility](../repositories/repository-settings.md#visibility).

### Shared configuration reload

Read once at startup from `INGOT_SHARED_CONFIGURATION_RELOAD`, or from the legacy `REPOSILITE_SHARED_CONFIGURATION_RELOAD` when the `INGOT_` name is not set or empty. It applies only with `--shared-configuration`. It is not a local configuration key, so it has no `INGOT_LOCAL_` form.

| Value | Meaning |
| --- | --- |
| `false` (default) | The file is read at start only. A change needs a restart, and a save on the dashboard or through the API writes the file back. |
| `true` | The file is checked every 10 seconds and a changed document is applied, including a rewrite that keeps the modification time and a swap of a Kubernetes `..data` link. The API refuses writes to the domains the file holds with `409`, names the file in the message and writes nothing. A document that does not parse keeps the settings in force and logs one error. |

The value is compared without regard to case, and an empty value counts as not set. Any other value stops the startup with a message that names `INGOT_SHARED_CONFIGURATION_RELOAD`. With the database as the shared source the variable has no effect, and the instance logs one warning at startup. See [Shared settings source](configuration-and-startup.md#shared-settings-source).

The Helm chart sets this variable to `true`, and adds `--shared-configuration` with the mounted file to `INGOT_OPTS`, when its `sharedConfiguration` block is enabled. See [Run on Kubernetes](../../set-up/kubernetes/run-on-kubernetes.md#keep-the-shared-settings-in-git).

### Settings secret references

Read once at startup. They turn on the `${env:NAME}` and `${file:PATH}` references in secret fields of the shared settings, and they name what a reference may read. The stored document keeps the reference, so the secret itself is not in the database. The syntax and the failure rules are in [Settings secret references](configuration-and-startup.md#settings-secret-references).

| Variable | Default | Meaning |
| --- | --- | --- |
| `INGOT_SETTINGS_SECRET_REFERENCES` | `false` | `true` resolves references. `false` or unset keeps every value as plain text. Any other value stops the startup. The legacy spelling `REPOSILITE_SETTINGS_SECRET_REFERENCES` is read when the `INGOT_` name is not set or empty. |
| `INGOT_SETTINGS_SECRET_ENV` | empty | Comma separated names of the variables that `${env:NAME}` may read. Empty refuses every `${env:...}`. The legacy spelling `REPOSILITE_SETTINGS_SECRET_ENV` is the fallback. |
| `INGOT_SETTINGS_SECRET_FILES` | empty | Comma separated absolute directories that `${file:PATH}` may read from. A file outside them, or reached through `..` or a symbolic link that leaves them, is refused. Empty refuses every `${file:...}`. The legacy spelling `REPOSILITE_SETTINGS_SECRET_FILES` is the fallback. |

The settings encryption variables follow. They are read from the environment only, see [Settings encryption](../settings/settings-encryption.md).

| Variable | Default | Meaning |
| --- | --- | --- |
| `INGOT_SETTINGS_KEY` | unset | Base64 of 32 random bytes, the key that seals the secret values of the shared settings. Setting it together with `INGOT_SETTINGS_KEY_FILE` stops the startup. The legacy spelling `REPOSILITE_SETTINGS_KEY` is read when the `INGOT_` name is not set. |
| `INGOT_SETTINGS_KEY_FILE` | unset | Absolute path of a file that holds the same key, for Docker and Kubernetes secrets. One trailing line break is ignored. The legacy spelling `REPOSILITE_SETTINGS_KEY_FILE` is the fallback. |
| `INGOT_SETTINGS_KEY_PREVIOUS` | unset | The key a rotation starts from. It is only used to read values that the previous key sealed. The legacy spelling `REPOSILITE_SETTINGS_KEY_PREVIOUS` is the fallback. |
| `INGOT_SETTINGS_KEY_PREVIOUS_FILE` | unset | The file form of `INGOT_SETTINGS_KEY_PREVIOUS`. The legacy spelling `REPOSILITE_SETTINGS_KEY_PREVIOUS_FILE` is the fallback. |
| `INGOT_SETTINGS_ENCRYPTION` | `optional` | `optional` seals the secrets when a key is set and starts as before without one. `required` stops the startup without a key and refuses to store a secret while no key is active. The legacy spelling `REPOSILITE_SETTINGS_ENCRYPTION` is the fallback. |

The variables are read from the environment only. A value in the shared settings cannot turn them on or widen the lists. The value of the switch is compared without regard to case, and an empty value counts as not set.

### Remote version check

Read each time Ingot refreshes its latest-version answer, which happens at most once an hour. The first of these that is set wins: the system property `ingot.status.remote-version-check`, the environment variable `INGOT_STATUS_REMOTE_VERSION_CHECK`, the system property `reposilite.status.remote-version-check`, the environment variable `REPOSILITE_STATUS_REMOTE_VERSION_CHECK`. Nothing set means on.

| Value | Meaning |
| --- | --- |
| `true` (default) | Ingot asks the release endpoint for the newest version at most once an hour. |
| `false` | Ingot makes no request, and reports the running version as the latest. |

The variables compare the value without regard to case, and an empty value counts as not set. Any other value is ignored, one warning names the variable, and the next source decides. The property keeps its older meaning: `true` turns the check on and every other value turns it off. See [Outbound connections](outbound-connections.md) for every other connection Ingot can open.

### Other system properties

| System property | Default | Meaning |
| --- | --- | --- |
| `ingot.status.remote-version-check` | `true` | `false` turns off the hourly check for a newer Ingot version. The environment variable `INGOT_STATUS_REMOTE_VERSION_CHECK` is the same switch without a JVM option, and the property wins over it. The older name `reposilite.status.remote-version-check` is read when the `ingot.` property is not set. See [Remote version check](#remote-version-check). |
| `ingot.status.remote-version-url` | `https://api.github.com/repos/OneLiteFeatherNET/ingot/releases/latest` | Address that the version check asks for the latest release. There is no `reposilite.` fallback. |
| `ingot.javadocs.max-entry-bytes` | `10485760` (10 MiB) | Largest size in bytes of one file inside a javadoc jar that Ingot unpacks for the javadoc viewer. Files above it are rejected. The default was 2 MiB before. The older name `reposilite.javadocs.max-entry-bytes` is read when the `ingot.` property is not set. |
| `reposilite.maven.maxAge` | `3600` | Seconds used in `Cache-Control: public, max-age=<value>` of file responses that are cacheable. |
| `reposilite.redirect.default-repository` | empty | Name of a repository. When set, the `redirect` plugin serves the top-level directories of that repository from the root path too. Empty turns the plugin off. |
| `reposilite.ldap.disable-user-password-authentication` | `false` | `true` makes the LDAP Basic authenticator skip the check of the user password against the directory. See the warning below. |
| `javalin.maxRequestSize` | Javalin default | Largest HTTP request body in bytes. |

{% hint style="warning" %}
`reposilite.ldap.disable-user-password-authentication=true` accepts an LDAP user without verifying the password that the client sent. Use it only when something else in front of Ingot already verified the user.
{% endhint %}

### Lucene search backend

The Lucene plugin is not part of the image. Its jar, `lucene-plugin.jar`, is installed in the plugins directory, as described in [Install a plugin](../../manage/plugins/install-a-plugin.md), and the jar is its switch. Each variable falls back to its `REPOSILITE_LUCENE_` spelling when the `INGOT_` name is unset or blank. The rules and the single-writer obligation are in the [Lucene search backend](../settings/lucene-search-backend.md) reference.

| Environment variable | Legacy environment variable | Default | Range or values | Meaning |
| --- | --- | --- | --- | --- |
| `INGOT_LUCENE_DIRECTORY` | `REPOSILITE_LUCENE_DIRECTORY` | `search/lucene` below the data directory | Absolute path of a directory | Where the index lives. A file at that path is refused. |
| `INGOT_LUCENE_MIN_FREE_BYTES` | `REPOSILITE_LUCENE_MIN_FREE_BYTES` | `1073741824` | Whole number of bytes, zero or more | Free space the index volume keeps. Below it the index stops growing. |

## Related pages

* [Configuration file and startup parameters](configuration-and-startup.md)
* [Storage providers](../repositories/storage-providers.md)
* [Upgrade changes and supported paths](../../release-notes/upgrade-changes.md)
