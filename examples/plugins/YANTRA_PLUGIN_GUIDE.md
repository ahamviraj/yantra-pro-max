# Yantra Test Plugins — Install & Usage Guide

This guide explains how to install, enable, and test the two example Yantra plugins (`yantra_plugin: 1`):

1. **Cyber PIN Lockscreen** (`com.yantra.example.lockscreen`) — `compose_template` + sandboxed `lua` keypad lockscreen
2. **Cyber Minimal Desktop** (`com.yantra.example.desktop`) — `webview` custom launcher desktop using `window.yantra`

---

## Where the Plugin Files Are Located

On your currently connected device (`/sdcard/`):
- `/sdcard/cyber-lockscreen.zip` (and folder `/sdcard/cyber-lockscreen/`)
- `/sdcard/cyber-desktop.zip` (and folder `/sdcard/cyber-desktop/`)

*(On Infinix X1101B from earlier, the same files are under `/sdcard/yantra/plugins/`.)*

---

## Method 1: Install & Use via Settings UI (`Plugins & Extensions`)

1. Open Yantra and go to **Settings -> Plugins & Extensions** (or run `plugin ui` in the Yantra terminal).
2. Under **Install Plugin**:
   - Tap **Import .zip/.ypkg** and pick `/sdcard/cyber-lockscreen.zip` (or tap **Import Folder** and pick `/sdcard/cyber-lockscreen`).
   - Repeat for `/sdcard/cyber-desktop.zip` (or `/sdcard/cyber-desktop`).
3. Toggle the switch ON beside each plugin card and tap **Approve & Enable** on the **Approve Plugin Permissions** dialog:
   - `com.yantra.example.lockscreen` requests: `lock.control`, `storage`
   - `com.yantra.example.desktop` requests: `apps.read`, `apps.launch`, `lock.control`
4. Activate them on their plugin cards:
   - On **Cyber PIN Lockscreen**, tap **Set Lock** (updates to **Active Lock ✓**).
   - On **Cyber Minimal Desktop**, tap **Use Desktop**.

---

## Method 2: Install & Use via Yantra Terminal (CLI)

### 1. Import the Packages
Run either command to open the Android file/folder picker:
- Zip archive:
  ```text
  plugin import -zip
  ```
- Unpacked folder:
  ```text
  plugin import
  ```

### 2. Inspect Installed Plugins
```text
plugin list
plugin info com.yantra.example.lockscreen
plugin info com.yantra.example.desktop
```

### 3. Grant Permissions & Enable
```text
plugin grant com.yantra.example.lockscreen all
plugin enable com.yantra.example.lockscreen

plugin grant com.yantra.example.desktop all
plugin enable com.yantra.example.desktop
```

---

## Using the Two Example Plugins

### Cyber PIN Lockscreen (`com.yantra.example.lockscreen`)
- **Set as active lockscreen**:
  ```text
  plugin lock set com.yantra.example.lockscreen
  ```
- **Lock now**: Run `lock` in the terminal (or tap **Lock** in Cyber Minimal Desktop).
- **Unlock**:
  - Enter `1` `2` `3` `4` and press **OK**.
  - Press **CLR** to reset the entered PIN.
- **Emergency Failsafe**:
  - Hold **Volume Up + Volume Down** together for ~2.5 seconds to forcibly dismiss a custom lockscreen.
- **Clear active lockscreen plugin**:
  ```text
  plugin lock set off
  ```

### Cyber Minimal Desktop (`com.yantra.example.desktop`)
- **Switch to the custom desktop**:
  ```text
  shell com.yantra.example.desktop
  ```
  *(Or tap **Use Desktop** in `Settings -> Plugins & Extensions`.)*
- **Controls inside the desktop**:
  - Header displays live clock, date, and bridge status (`YANTRA BRIDGE OK`).
  - Quick actions: **Terminal** (`cli`), **Native GUI** (`gui`), and **Lock** (`lock`).
  - Search input filters installed apps by app name or package name; tap any card to launch the app.
- **Switch back**: Tap **Terminal** or **Native GUI** at the top of the desktop, or run `shell cli` / `shell gui` in the terminal.
