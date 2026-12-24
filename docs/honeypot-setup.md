# Set up the honeypot

A honeypot is a fake computer that attackers may break into, so you can see what they do. Straja uses
[Cowrie](https://docs.cowrie.org). The files are in `agents/honeypot-shipper/`.

> **Not tried on a real server yet.** The shipper was tested with a made-up Cowrie log against a full copy of Straja.
> Nobody has run the server and Tailscale steps below for Straja so far.

**It must never run at home.** Rent a small Linux server for this alone, with nothing else on it, and expect to throw it
away one day. Check that your provider allows honeypots.

## 1. At home: allow the honeypot in

Put two long random values in the main settings file, then run `start-straja.cmd` again:

```
HONEYPOT_CLIENT_SECRET=...
INCIDENT_CLIENT_SECRET=...
```

The first lets the honeypot send events, and only that. The second lets Straja look up the attackers' addresses, which
also needs a free key from the IP lookup page.

## 2. Connect the server to your PC

Straja listens only on your PC. [Tailscale](https://tailscale.com) can open two paths to the server, without opening
anything on your router.

**First limit the server.** By default every Tailscale device can reach every other one. Give the server the tag
`tag:honeypot`, and replace the "allow everything" rule in your access controls, so that a broken-into server reaches
nothing else:

```json
{
  "tagOwners": { "tag:honeypot": ["autogroup:admin"] },
  "grants": [
    { "src": ["autogroup:member"], "dst": ["autogroup:member"], "ip": ["*"] },
    { "src": ["tag:honeypot"], "dst": ["100.x.y.z"], "ip": ["tcp:8443", "tcp:8444"] }
  ]
}
```

`100.x.y.z` is the Tailscale address of your PC. Then, on the PC, share exactly two paths. Use `serve`, never `funnel`,
which would make them public:

```powershell
tailscale serve --bg --https=8443 --set-path=/api/ingest/events http://127.0.0.1:8080/api/ingest/events
```

```powershell
tailscale serve --bg --https=8444 --set-path=/realms/straja/protocol/openid-connect/token http://127.0.0.1:5173/auth/realms/straja/protocol/openid-connect/token
```

## 3. On the server

1. Move the server's own SSH to another port, or use it only through Tailscale, and **test that you can still log in**.
   Cowrie takes over port 22.
2. Install Docker and Tailscale, and join with the tag: `sudo tailscale up --advertise-tags=tag:honeypot`.
3. Copy the folder `agents/honeypot-shipper/` to the server.
4. Copy the example settings file in that folder to `.env` and fill it in. `CLIENT_SECRET` is the value of
   `HONEYPOT_CLIENT_SECRET`. Copy nothing else from home.
5. In the provider's firewall allow ports 22 and 23 from everywhere, and your own SSH port only from you.
6. Check the way home. This must print 401, because it sends no token:
   `curl -s -o /dev/null -w '%{http_code}\n' -X POST https://YOUR-PC.YOUR-TAILNET.ts.net:8443/api/ingest/events`
7. Start it with `docker compose up -d --build`, and read `docker compose logs shipper`.

Attackers appear on the **Attacks** page as soon as they find the server.

## Good to know

- Your PC may be off. The shipper keeps its place in the log and sends the rest later.
- Cowrie keeps files that attackers download. Treat everything on the server as malware, and never copy it home.
- Update from time to time: `docker compose pull && docker compose up -d --build`.
- To stop trusting the server, change `HONEYPOT_CLIENT_SECRET`, start Straja again and remove the server from Tailscale.
