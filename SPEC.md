# monday.com for Mule 4: spec

- API: GraphQL, `POST https://api.monday.com/v2`, API token in the `Authorization` header as is.
- Test account: Green Dolphin's own, vault `gd-monday` key `api_token`. Live tests create and delete their own board.
- Terms (2026-12-15): Terms of Service 2.7 allows scripts and third-party tools acting under your account; the Acceptable Use Policy bans access other than through the provided interface and automated requests faster than a human could send. API only, low volume, no browser scripting.
- Not on Exchange by name (monday, monday.com; 2026-12-15).
- State: built, unit + live + MUnit pass, draft release v0.1.0. Next: independent review by platforms-marketing, then READY TO GO LIVE.
