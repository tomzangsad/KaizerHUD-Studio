#!/usr/bin/env node

const args = process.argv.slice(2);
const DRY_RUN = args.includes('--dry-run') || process.env.DRY_RUN === '1';

const REPO = process.env.GITHUB_REPOSITORY || 'tomzangsad/KaizerHUD-Studio';
const RAW_WEBHOOK = (process.env.DISCORD_ROLES_WEBHOOK_URL || '').trim();
const WEBHOOK_URL = RAW_WEBHOOK.replace(/\/github\/?$/i, '');
const MESSAGE_ID = (process.env.DISCORD_MESSAGE_ID || '').trim();

const EMBED_TITLE = (process.env.EMBED_TITLE || 'Notification Roles').trim();
const EMBED_DESCRIPTION = (
  process.env.EMBED_DESCRIPTION ||
  [
    'React below to choose which updates you want to be pinged for:',
    '',
    '🚀 **Release Ping** — New version updates',
    '👀 **Sneak Peeks** — Upcoming feature previews',
  ].join('\n')
).trim();

function clip(text, max) {
  const s = String(text || '').trim();
  if (s.length <= max) return s;
  return s.slice(0, Math.max(0, max - 3)).trimEnd() + '...';
}

function buildPayload() {
  const avatarUrl = `https://raw.githubusercontent.com/${REPO}/main/src-tauri/icons/icon.png`;

  const embed = {
    title: clip(EMBED_TITLE, 256),
    color: 0xf2c86c,
    thumbnail: { url: avatarUrl },
    description: clip(EMBED_DESCRIPTION, 4096),
    footer: {
      text: 'KaizerHUD Studio',
    },
  };

  return {
    username: 'KaizerHUD Studio',
    avatar_url: avatarUrl,
    embeds: [embed],
  };
}

function validateDiscordEmbed(payload) {
  const e = payload.embeds[0];
  if (!e.title || e.title.length > 256) throw new Error('Embed title exceeds 256 chars');
  if (e.description && e.description.length > 4096) throw new Error('Embed description exceeds 4096 chars');
  const total = (e.title?.length || 0) + (e.description?.length || 0) + (e.footer?.text?.length || 0);
  if (total > 6000) throw new Error(`Total embed characters (${total}) exceed Discord limit 6000`);
  return total;
}

async function main() {
  if (!DRY_RUN && !WEBHOOK_URL) {
    console.log('DISCORD_ROLES_WEBHOOK_URL secret is not set — skipping Discord post.');
    return;
  }

  const payload = buildPayload();
  const totalChars = validateDiscordEmbed(payload);

  if (DRY_RUN) {
    console.log(JSON.stringify(payload, null, 2));
    console.error(`[dry-run] Valid Discord roles embed (${totalChars} chars).`);
    return;
  }

  if (MESSAGE_ID) {
    const editUrl = `${WEBHOOK_URL}/messages/${encodeURIComponent(MESSAGE_ID)}`;
    const res = await fetch(editUrl, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ embeds: payload.embeds }),
    });
    if (!res.ok) {
      const bodyText = await res.text().catch(() => '');
      throw new Error(`Discord webhook edit failed with HTTP ${res.status}: ${clip(bodyText, 300)}`);
    }
    console.log(`Discord roles embed updated (HTTP ${res.status}, message_id=${MESSAGE_ID}).`);
    return;
  }

  const sep = WEBHOOK_URL.includes('?') ? '&' : '?';
  const res = await fetch(`${WEBHOOK_URL}${sep}wait=true`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  if (!res.ok) {
    const bodyText = await res.text().catch(() => '');
    throw new Error(`Discord webhook failed with HTTP ${res.status}: ${clip(bodyText, 300)}`);
  }
  const data = await res.json().catch(() => null);
  console.log(`Discord roles embed sent (HTTP ${res.status}, message_id=${data?.id || 'unknown'}).`);
}

main().catch((err) => {
  console.error(err?.message || String(err));
  process.exit(1);
});
