# Green Dolphin connector for use with monday.com

<img src="assets/icon.svg" alt="" width="96">

A free Mule 4 connector module for the monday.com GraphQL API: boards, items, column values, updates and any other query.

Compatible with Mule 4.

by Green Dolphin Software

This connector is independent of monday.com and MuleSoft and is not endorsed by either; monday.com is a trademark of monday.com Ltd.

Page: [greendolphin.ai/plugins/mule-monday](https://greendolphin.ai/plugins/mule-monday)

This connector is independent of monday.com and MuleSoft and is not endorsed by either. monday.com is a trademark of monday.com Ltd. MuleSoft is a trademark of Salesforce, Inc.

## Overview

- **What it does:** reads and changes monday.com boards and items from a Mule flow, and runs any other GraphQL query or mutation.
- **Who it is for:** Mule 4.6 or later (Java 17) developers who need to read or write monday.com data.
- **What it needs:** a monday.com API token and network access to `https://api.monday.com/v2`.
- **What it does not do:** it does not retry failed calls, does not page automatically, and has no operations for webhooks or board creation (use `monday:run-graphql` for those). File upload is not possible with this connector: monday.com's `add_file_to_column` needs a multipart request to its separate file address, and the connector only sends JSON to `v2`. This connector is independent of monday.com and MuleSoft and is not endorsed by either; monday.com is a trademark of monday.com Ltd.. When we searched Exchange for "monday" and "monday.com" by name on 2026-12-15, we found no connector.

## Install

Download `mule-monday-connector-0.1.3-mule-plugin.jar` and `mule-monday-connector-0.1.3.pom` from the [release](https://github.com/green-dolphin-software/mule-monday-connector/releases/latest) (the client code is packed inside the jar):

```
mvn install:install-file -Dfile=mule-monday-connector-0.1.3-mule-plugin.jar -DpomFile=mule-monday-connector-0.1.3.pom -Dclassifier=mule-plugin -Dpackaging=jar
```

```xml
<dependency>
  <groupId>ai.greendolphin.connectors</groupId>
  <artifactId>mule-monday-connector</artifactId>
  <version>0.1.3</version>
  <classifier>mule-plugin</classifier>
</dependency>
```

The connector's parent is not in Maven Central: add `https://repository.mulesoft.org/releases/` as a repository and as a plugin repository in your Maven `settings.xml`.

## Setup

Add a `monday:config` with the connection `monday:api-token-connection`:

| Field | Required | Default | Meaning |
|---|---|---|---|
| `apiToken` | yes | none | Your monday.com API token. Sent as is in the `Authorization` header. Printable ASCII only; surrounding spaces are removed. Store it as a secure property. |
| `baseUrl` | no | `https://api.monday.com/v2` | API endpoint. Must be https (http only for localhost), with no `?`, `#` or user info. |
| `apiVersion` | no | `2026-10` | Sent as the `API-Version` header on every call. Must look like `2026-10` (year, then month 01, 04, 07 or 10). |

**Where to get the token:** in monday.com, click your profile picture, then Developers, then API token, then Show, and copy the token. Admins can also find it under Administration, Connections, Personal API token. A personal token has all scopes and mirrors what its user can do in monday.com, so the connector can do what that user can do on the boards. Give that user access only to the boards you need.

When the connection is tested, the connector runs `me` and fails if monday.com rejects the token.

## Operations

All operations return the `data` object of the GraphQL reply as JSON (`application/json`). Ids (board, item) must be digits only, 1 to 20 characters; anything else fails with `MONDAY:CLIENT` before any call is made. Values you pass always travel as GraphQL variables, never spliced into the query text.

### `monday:get-me`
Inputs: none. Output: the user the token belongs to. Shortened example:
```json
{"me":{"id":"12345678","name":"Test User"}}
```

### `monday:list-boards`
Inputs: `limit` (integer, optional, default 25, range 1 to 500; a higher value is cut to 500 without an error), `page` (integer, optional, default 1, minimum 1). Keep asking for the next `page` until one comes back empty. Shortened example:
```json
{"boards":[{"id":"1234567890","name":"Leads","state":"active"}]}
```

### `monday:list-items`
Inputs: `boardId` (required), `limit` (optional, default 25, 1 to 500). Returns the first page of the board's items and a `cursor`. Shortened example:
```json
{"boards":[{"items_page":{"cursor":"MSw0NTY...","items":[
  {"id":"111","name":"New lead","state":"active","created_at":"2026-12-15T10:00:00Z","updated_at":"2026-12-15T10:00:00Z",
   "board":{"id":"1234567890"},"column_values":[{"id":"text","type":"text","text":"From Mule","value":"\"From Mule\""}]}]}}]}
```
The `cursor` is null when there are no more items.

### `monday:list-next-items`
Inputs: `cursor` (required, from the previous page), `limit` (optional, default 25, 1 to 500). Output: `{"next_items_page":{"cursor":...,"items":[...]}}`, with items in the same shape as above.

### `monday:get-item`
Inputs: `itemId` (required). Output: `{"items":[{...item...}]}`. An id that does not exist returns `{"items":[]}`, not an error.

### `monday:create-item`
Inputs: `boardId` (required), `name` (required, not blank), `columnValues` (optional JSON object as text, monday.com's column values format). Output: `{"create_item":{...item...}}`.

### `monday:update-item`
Inputs: `boardId`, `itemId`, `columnValues` (all required; `columnValues` is a JSON object). Output: `{"change_multiple_column_values":{...item...}}`.

### `monday:add-update`
Inputs: `itemId` (required), `body` (required, not blank). Posts a comment on the item. Output: `{"create_update":{"id":"987"}}`.

### `monday:archive-item`
Inputs: `itemId`. Output: `{"archive_item":{"id":"111","state":"archived"}}`.

### `monday:delete-item`
Inputs: `itemId`. Output: `{"delete_item":{"id":"111","state":"deleted"}}`.

### `monday:run-graphql`
Inputs: `query` (required, 1 to 20000 characters), `variables` (optional JSON object as text). Sends the query exactly as you write it: do not build that text from untrusted input, put values in `variables`. Output: the `data` object of your query.

Item operations return, for each item, `id name state created_at updated_at`, the `board` id, and each column's `id`, `type`, `text` and `value`. Not every column type supports `text` and `value`: dependency columns, for example, always return null for both. Read those columns with `monday:run-graphql` and the column type's own fields.

## Example

```xml
<monday:config name="Monday_Config">
  <monday:api-token-connection apiToken="${secure::monday.token}"/>
</monday:config>

<flow name="newLead">
  <monday:create-item config-ref="Monday_Config" boardId="1234567890" name="New lead"
      columnValues="#[write({text: 'From Mule'}, 'application/json')]"/>
  <set-variable variableName="itemId" value="#[payload.create_item.id]"/>
  <monday:add-update config-ref="Monday_Config" itemId="#[vars.itemId]" body="Created from Mule"/>
</flow>
```

## Errors and fixes

Errors are raised as `MONDAY:<TYPE>`. Messages contain only the HTTP status and, where there is one, monday.com's error code. They never contain the token, item or board ids, or monday.com's message text.

| Error | Cause | What to do |
|---|---|---|
| `MONDAY:AUTH` | HTTP 401 or 403, or an authentication or forbidden error code | Check the token, that it was not revoked, and that its user can see the board or item. |
| `MONDAY:RATE_LIMIT` | HTTP 429, or a rate, complexity, budget, daily or concurrency limit code | Wait and call again later; send fewer or smaller requests. The connector does not retry. |
| `MONDAY:CLIENT` | Invalid input (bad id, empty name, body or cursor, column values or variables that are not a JSON object, query over 20000 characters), bad base URL or API version, missing token, or monday.com returned another error (for example an unknown column or item) | Fix the input or the query. The message says which part. |
| `MONDAY:SERVER` | HTTP 5xx, or a reply with no `data` | Try again later. |
| `MONDAY:CONNECTIVITY` | Cannot connect, the call failed in transit, or it took longer than 60 seconds | Check the network and the base URL. After a timeout, a mutation may still have been made: check before repeating it. |

## Limits and privacy

- **Time limit:** each call is limited to 60 seconds in total, including reading the reply, then fails with `MONDAY:CONNECTIVITY`. Connecting alone is limited to 10 seconds.
- **Page size:** `list-boards`, `list-items` and `list-next-items` return at most 500 per call.
- **Retries:** none.
- **Rate limits:** set by monday.com for your account and plan; they surface as `MONDAY:RATE_LIMIT`. The connector sends one request per operation.
- **Privacy:** requests go only to the base URL you configure (default `https://api.monday.com/v2`), with your token. The connector stores nothing and has no telemetry. Numbers in requests and replies are passed on unchanged.

## Versions

- 0.1.3: current release (see Install). Display name is now "Green Dolphin connector for use with monday.com", as monday.com's trademark rules ask. Nothing else changes: same Maven coordinates, same `monday:` prefix, same operations and error codes.
- 0.1.3: current release (see Install). Display name is now "Green Dolphin connector for use with monday.com".
- 0.1.2: Our own icon now shows inside the connector file (Studio and the Mule tools), and the connector file carries full project details (description, MIT licence, authors, source link). No change to what the operations do.
- 0.1.1: fixes a bug in 0.1.0 where a call could hang when the reply stalled halfway; a call is now limited to 60 seconds in total.
- 0.1.0: do not use. Upgrade to 0.1.2.

Support: https://greendolphin.ai/contact

## How it was tested

- 13 unit tests on a local mock server (a reply that stalls halfway, token and API version headers, rate, daily and concurrency limits, variables, id and input validation, page size, error mapping without leaks in both of monday.com's error shapes, bad tokens and base URLs, numbers unchanged in requests and replies).
- 2 live tests of the client against a real monday.com account: on a temporary board, create 5 items with a column value each, read all 5 and their values back across pages, then update, comment on, archive and delete items; and a bad token giving an auth error. The board is deleted afterwards.
- 4 MUnit tests in a real Mule 4.6 runtime, run from an empty Maven folder with only the two release files installed: `get-me`, `list-boards`, and `create-item` + `update-item` + `add-update` on a temporary board against the real account, plus a bad item id raising `MONDAY:CLIENT`.

```
mvn -f monday-client/pom.xml install
mvn -f monday-connector/pom.xml install
GD_MONDAY_TOKEN=... mvn -f monday-example/pom.xml test
```

License: MIT, Copyright (c) 2026 Green Dolphin Software.

---
**Built by [Green Dolphin Software](https://greendolphin.ai)** - we build integrations and plugins for Salesforce, MuleSoft and the tools around them.
Need a custom plugin or an integration built? [Tell us about your project](https://greendolphin.ai/intake?utm_source=mulesoft&utm_medium=plugin&utm_campaign=mule-monday-connector)
