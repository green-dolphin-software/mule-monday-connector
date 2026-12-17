# monday.com for Mule 4

<img src="assets/icon.svg" alt="" width="96">

A free Mule 4 connector module for the monday.com GraphQL API: boards, items, column values, updates and any other query, by Green Dolphin Software.

For Mule 4.6 or later (Java 17). Not affiliated with or endorsed by monday.com or MuleSoft. When we searched Exchange for "monday" and "monday.com" by name on 2026-12-15, we found no connector.

## Operations

| Operation | monday.com call |
|---|---|
| `monday:get-me` | `me` (the user the token belongs to) |
| `monday:list-boards` | `boards(limit, page)` |
| `monday:list-items` | first `items_page` of a board, up to 500 items, with a `cursor` |
| `monday:list-next-items` | `next_items_page(cursor)` |
| `monday:get-item` | `items(ids)` |
| `monday:create-item` | `create_item` (name, optional column values as a JSON object) |
| `monday:update-item` | `change_multiple_column_values` |
| `monday:add-update` | `create_update` (a comment on an item) |
| `monday:archive-item` | `archive_item` |
| `monday:delete-item` | `delete_item` |
| `monday:run-graphql` | any query or mutation, values as a JSON `variables` object |

The named operations send your values as GraphQL variables, never spliced into the query text. `monday:run-graphql` sends the query exactly as you write it: do not build that text from untrusted input, put values in `variables`.

Connection `monday:api-token-connection`: your monday.com API token and an optional base URL (https only, http for localhost). Every call sends a fixed `API-Version` header, `2026-10` unless you set `apiVersion` on the connection. Typed errors: `MONDAY:AUTH`, `RATE_LIMIT`, `CLIENT`, `SERVER`, `CONNECTIVITY`. Error messages never contain the token, item or board ids, or monday.com's message text, only the HTTP status and, where there is one, monday.com's error code. Requests are not retried.

```xml
<monday:config name="Monday_Config">
  <monday:api-token-connection apiToken="${secure::monday.token}"/>
</monday:config>

<flow name="newLead">
  <monday:create-item config-ref="Monday_Config" boardId="1234567890" name="New lead"
      columnValues="#[write({text: 'From Mule'}, 'application/json')]"/>
</flow>
```

## Good to know

- `get-item` with an id that does not exist returns `{"items":[]}`, not an error. Check for an empty array.
- The item operations return each column's `text` and `value`. Not every column type supports these: dependency columns, for example, always return null for both. Read those columns with `monday:run-graphql` and the column type's own fields.

## Install

Download `mule-monday-connector-0.1.1-mule-plugin.jar` and `mule-monday-connector-0.1.1.pom` from the release (the client code is packed inside the jar):

```
mvn install:install-file -Dfile=mule-monday-connector-0.1.1-mule-plugin.jar -DpomFile=mule-monday-connector-0.1.1.pom -Dclassifier=mule-plugin -Dpackaging=jar
```

```xml
<dependency>
  <groupId>ai.greendolphin.connectors</groupId>
  <artifactId>mule-monday-connector</artifactId>
  <version>0.1.1</version>
  <classifier>mule-plugin</classifier>
</dependency>
```

**Page size:** `list-boards` returns at most 500 boards per call. A higher `limit` is cut down to 500 without an error, so keep asking for the next `page` until one comes back empty.

**Time limit:** each call is limited to 60 seconds, including reading the reply, and then fails with `MONDAY:CONNECTIVITY`. A create, update, archive, delete or other mutation that times out may still have been made.

The connector's parent is not in Maven Central: add `https://repository.mulesoft.org/releases/` as a repository and as a plugin repository in your Maven `settings.xml`.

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
