# Motivation Bot (inside PARS_CHAT)

A separate public Telegram bot project stored in this repository. It does not modify the PARS CHAT Android app.

## What it does
- Public multi-user Telegram bot with inline buttons.
- Users can request a new video on demand.
- Users can opt in to daily delivery and choose a daily quantity.
- Admins can submit licensed/owned videos to the bot; the bot archives them in the configured private Telegram channel and stores their Telegram `file_id`.
- Prevents repeatedly sending the same item to a user until the available pool has been exhausted.
- Supabase stores users, videos, and delivery state.

## Important Instagram limitation
This project does **not** scrape or bypass Instagram access controls. Instagram links are not direct video files, and arbitrary Reels cannot reliably or lawfully be downloaded through an unofficial endpoint. Add only videos you own, have permission to redistribute, or obtain through an authorized Meta API workflow. The initial version supports admin-uploaded videos and stores their Telegram `file_id` in the private archive.

## Deployment
GitHub Actions runs the bot in short polling windows and checks daily deliveries on a schedule. This is not an always-on server: GitHub scheduled jobs can be delayed, and the bot may respond with a delay of several minutes. For high-volume or near-real-time service, move polling to an always-on host later.

### 1. Create Supabase project
Run `schema.sql` in the Supabase SQL Editor.

### 2. Configure GitHub Actions secrets
In the repository, open **Settings → Secrets and variables → Actions** and add:

- `TELEGRAM_BOT_TOKEN`: token from BotFather
- `TELEGRAM_ARCHIVE_CHAT_ID`: private archive channel ID (example: `-100...`)
- `ADMIN_IDS`: comma-separated Telegram numeric user IDs
- `SUPABASE_URL`: Supabase project URL
- `SUPABASE_SERVICE_ROLE_KEY`: Supabase service-role key (keep private)

Never commit tokens or service-role keys to the repository or send them in chat.

### 3. Enable Actions
Open the repository's Actions tab and enable workflows. The workflows are at `.github/workflows/motivation-bot-poll.yml` and `.github/workflows/motivation-bot-daily.yml`.

### 4. Use the bot
- `/start` — open the menu
- `/myid` — show your Telegram numeric user ID (use it in `ADMIN_IDS`)
- `/daily 5 09:00 Asia/Tehran` — opt in to 5 daily videos at 09:00 Tehran time
- `/off` — stop daily delivery
- `/help` — commands

An admin can send a video to the bot in a private chat with an optional caption. The bot copies it into the private archive and registers it for users. The bot must be an administrator in that channel with permission to post.

## Notes
- Keep the archive channel private.
- Telegram Bot API file IDs are bot-specific; the same bot must archive and resend videos.
- Telegram delivery limits, GitHub Actions quotas, Supabase quotas, and applicable platform/content rights apply.
