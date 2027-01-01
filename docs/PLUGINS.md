# Yantra Plugin Platform (`yantra_plugin: 1`)

Yantra supports composable multi-runtime plugins installed from `.zip` / `.ypkg` archives or folders (`plugin import [-zip]`, `Settings -> Plugins & Extensions`), while remaining backwards compatible with legacy `yantra_gui: 1` (`manifest.json`) desktop packages.

## Manifest (`yantra-plugin.json`)

```json
{
  "yantra_plugin": 1,
  "id": "com.example.starter",
  "name": "Starter Pack",
  "version": "1.0.0",
  "author": "You",
  "description": "Custom clock widget, lockscreen, and CLI command",
  "permissions": ["apps.read", "apps.launch", "cli.exec", "lock.control", "storage"],
  "extensions": [
    {
      "id": "clock",
      "type": "widget",
      "title": "Minimal Clock",
      "runtime": "compose_template",
      "entry": "widgets/clock.json",
      "script": "widgets/clock.lua",
      "colSpan": 2,
      "rowSpan": 1,
      "slot": "home",
      "refreshIntervalMs": 1000
    },
    {
      "id": "lock",
      "type": "lockscreen",
      "title": "Terminal Lock",
      "runtime": "compose_template",
      "entry": "lock/screen.json",
      "script": "lock/screen.lua"
    },
    {
      "id": "hello",
      "type": "command",
      "title": "Hello Command",
      "runtime": "lua",
      "entry": "commands/hello.lua",
      "commandName": "hello",
      "commandDescription": "Prints a custom greeting",
      "commandArgs": ["--loud"]
    }
  ]
}
```

## Extension Types & Runtimes
- **`widget`**: `compose_template` (+ optional Lua `script`) or `webview`; slots: `home` (`colSpan × rowSpan`), `cli_header`, `cli_footer`.
- **`lockscreen`**: `compose_template` (+ Lua) or `webview`; renders full-screen over Yantra until `yantra.lock.unlock()` is called. Built-in hardware failsafe: hold **Volume Up + Volume Down** for ~2.5s to bypass any broken lock plugin.
- **`desktop`**: `webview` full-screen desktop shell (compatible with `shell <id>`).
- **`command`**: `lua` script registered into the terminal and `SuggestionEngine` autocomplete.

## Sandboxed Lua API (`yantra.*`)
Third-party Lua runs in `PluginLuaSandbox` without `luajava`, `os`, or `io`. Host APIs require declared permissions:
- `yantra.ui.setState({ key = "value" })` — updates `{{key}}` template placeholders
- `yantra.state.get(k)` / `yantra.state.set(k, v)` (`storage`)
- `yantra.apps.list()` / `yantra.apps.launch(pkg)` (`apps.read` / `apps.launch`)
- `yantra.cli.exec(cmd)` / `yantra.cli.output(text)` (`cli.exec`)
- `yantra.http.get(url)` (`network`)
- `yantra.lock.lock()` / `yantra.lock.unlock()` (`lock.control`)
- `yantra.time.now()` — epoch milliseconds
