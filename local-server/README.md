# CLASS TRACK — Local College VPN Server

Run **CLASS TRACK** completely privately for **Dr. Ambedkar College, Pattambi** with zero cloud or Play Store dependency.

## Requirements
- Any Windows, macOS, or Linux college computer (or Raspberry Pi) with **Node.js 18+** installed.
- Zero `npm install` packages required — uses only built-in Node.js modules (`http`, `crypto`, `fs`).

## 1. Start the Local Server
```bash
cd local-server
node server.mjs
```
By default it listens on `http://0.0.0.0:8080` and persists data atomically inside `./data/classtrack-db.json`.

Custom port/folder (optional):
```bash
PORT=8080 DATA_DIR=/var/classtrack/data node server.mjs
```

## 2. Connect Teachers via Local VPN (Recommended)
1. Install **WireGuard**, **OpenVPN**, or **Tailscale** on the college server computer and each approved teacher's Android phone.
2. Do **NOT** forward port `8080` to the public internet.
3. Note the server's **VPN IP address** (e.g., `10.8.0.1` for WireGuard or `100.x.y.z` for Tailscale) or college Wi-Fi LAN IP (e.g., `192.168.1.50`).
4. In the **CLASS TRACK Android App**, open **Server URL** (on Login screen or **Profile → Local Server & Sync**):
   - Enter `http://10.8.0.1:8080`
   - Tap **Test Connection**
5. First account created becomes the **Super Admin**. All other teachers register and stay **Pending** until the Admin approves them.

## 3. Backups
- In the app (Admin): **Profile → Backup College Server** creates a timestamped JSON snapshot in `local-server/data/backups/`.
- You can also copy `local-server/data/classtrack-db.json` daily to an external drive.

## 4. Security Notes
- Passwords are hashed with per-user salted **scrypt**.
- Sessions use HMAC-SHA256 signed tokens with a randomly generated secret stored in `data/server-secret.key`.
- All RBAC permissions, mark bounds (`<= maxMarks`, non-negative), and immutable append-only audit logs are enforced server-side.
