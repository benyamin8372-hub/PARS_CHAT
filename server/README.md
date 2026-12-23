# PARS Search Node

A small, read-only search service for a trusted local network. It indexes PARS knowledge packs plus plain-text, Markdown, and HTML files placed in its content directory. It uses Python's built-in SQLite FTS5 extension and the Python standard library; no package installation is required.

## Run

From the repository root with Python 3.10+:

```bash
python server/pars_node.py
```

By default the service listens only on `127.0.0.1:8765`, indexes the included Persian foundations pack, and stores its index in `server/data/pars-node.sqlite3`.

To make it reachable from a phone on the same trusted Wi-Fi/LAN:

```bash
python server/pars_node.py --host 0.0.0.0 --port 8765
```

Allow inbound TCP port 8765 on the computer's private-network firewall only. Find that computer's private IPv4 address, then set the Android app's local search template to:

```
http://COMPUTER-LAN-IP:8765/search?q={query}
```

Example: `http://192.168.1.20:8765/search?q={query}`

The phone and host computer must be on the same LAN. No public internet is required. Add more local text sources under `server/content/`; subfolder names become their categories. Restart the node to index newly added files.

You can also add more knowledge packs:

```bash
python server/pars_node.py --host 0.0.0.0 --pack offline-packs/persian-foundations.v1.json --pack /path/to/another-pack.json
```

## API

- `GET /health`: engine status and indexed document count.
- `GET /search?q=words&limit=20`: JSON search response with title, category, snippet, relative document URL, and source.
- `GET /document/{id}`: complete plain-text document as JSON.

The Android app resolves relative document links against the configured server origin, renders results in-app, and can save the returned article text into its offline archive.

## Network and security

- The service is read-only over HTTP and has a basic per-IP request-rate limit.
- It does not expose file browsing, shell commands, write endpoints, or a web crawler.
- The server binds to localhost by default.
- Binding to `0.0.0.0` makes it reachable from other devices. Use only a trusted private network; do not port-forward it to the public internet.
- HTTP search queries are not encrypted on the LAN. Do not send sensitive queries over an untrusted Wi-Fi network. Use HTTPS if hosting the service beyond a trusted private network.
- The starter service is intended for a small home, school, or office network. It is not a hardened public production search service.
