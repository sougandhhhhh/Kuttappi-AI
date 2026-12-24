import { Pool } from "pg";
import { attachDatabasePool } from "@neon/functions";

const pool = new Pool({
  connectionString: process.env.DATABASE_URL,
  max: 5,
});
attachDatabasePool(pool);

let schemaReady: Promise<void> | null = null;

async function ensureSchema(): Promise<void> {
  if (!schemaReady) {
    schemaReady = pool
      .query(`
        CREATE TABLE IF NOT EXISTS kuttappi_events (
          sync_id TEXT PRIMARY KEY,
          title TEXT NOT NULL,
          description TEXT NOT NULL DEFAULT '',
          location TEXT NOT NULL DEFAULT '',
          start_millis BIGINT NOT NULL,
          end_millis BIGINT,
          category_id BIGINT NOT NULL DEFAULT 1,
          alarm_enabled BOOLEAN NOT NULL DEFAULT false,
          alarm_minutes_before INT NOT NULL DEFAULT 0,
          notification_enabled BOOLEAN NOT NULL DEFAULT false,
          notification_minutes_before INT NOT NULL DEFAULT 0,
          is_deleted BOOLEAN NOT NULL DEFAULT false,
          updated_at_millis BIGINT NOT NULL
        );
      `)
      .then(() => undefined);
  }
  return schemaReady;
}

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json",
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Headers": "Content-Type, X-Sync-Token",
      "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    },
  });
}

function isAuthorized(req: Request): boolean {
  const expected = process.env.KUTTAPPI_SYNC_TOKEN;
  if (!expected) return false;
  const provided = req.headers.get("x-sync-token") ?? "";
  return provided.length > 0 && provided === expected;
}

interface SyncEventPayload {
  sync_id: string;
  title: string;
  description?: string;
  location?: string;
  start_millis: number;
  end_millis?: number | null;
  category_id?: number;
  alarm_enabled?: boolean;
  alarm_minutes_before?: number;
  notification_enabled?: boolean;
  notification_minutes_before?: number;
  is_deleted?: boolean;
  updated_at_millis: number;
}

export default {
  async fetch(req: Request): Promise<Response> {
    if (req.method === "OPTIONS") {
      return jsonResponse({}, 204);
    }

    const url = new URL(req.url);
    const path = url.pathname.replace(/\/+$/, "") || "/";

    if (path === "/health" && req.method === "GET") {
      await ensureSchema();
      return jsonResponse({ ok: true, service: "kuttappi-sync" });
    }

    if (!isAuthorized(req)) {
      return jsonResponse({ error: "Unauthorized" }, 401);
    }

    await ensureSchema();

    try {
      if (path === "/events" && req.method === "GET") {
        const sinceParam = Number(url.searchParams.get("since") ?? "0");
        const since = Number.isFinite(sinceParam) && sinceParam > 0 ? sinceParam : 0;
        const result = await pool.query(
          `SELECT
             sync_id,
             title,
             description,
             location,
             start_millis::BIGINT AS start_millis,
             end_millis::BIGINT AS end_millis,
             category_id::BIGINT AS category_id,
             alarm_enabled,
             alarm_minutes_before,
             notification_enabled,
             notification_minutes_before,
             is_deleted,
             updated_at_millis::BIGINT AS updated_at_millis
           FROM kuttappi_events
           WHERE updated_at_millis > $1
           ORDER BY updated_at_millis ASC`,
          [since]
        );
        const events = result.rows.map((r) => ({
          sync_id: String(r.sync_id),
          title: String(r.title),
          description: String(r.description ?? ""),
          location: String(r.location ?? ""),
          start_millis: Number(r.start_millis),
          end_millis: r.end_millis == null ? null : Number(r.end_millis),
          category_id: Number(r.category_id ?? 1),
          alarm_enabled: Boolean(r.alarm_enabled),
          alarm_minutes_before: Number(r.alarm_minutes_before ?? 0),
          notification_enabled: Boolean(r.notification_enabled),
          notification_minutes_before: Number(r.notification_minutes_before ?? 0),
          is_deleted: Boolean(r.is_deleted),
          updated_at_millis: Number(r.updated_at_millis),
        }));
        return jsonResponse({ events, server_time: Date.now() });
      }

      if (path === "/events/upsert" && req.method === "POST") {
        const body = (await req.json()) as { events?: SyncEventPayload[]; event?: SyncEventPayload };
        const items: SyncEventPayload[] = Array.isArray(body.events)
          ? body.events
          : body.event
          ? [body.event]
          : [];

        if (items.length === 0) {
          return jsonResponse({ ok: true, count: 0 });
        }

        const client = await pool.connect();
        try {
          await client.query("BEGIN");
          for (const e of items) {
            if (!e.sync_id || !e.title) continue;
            await client.query(
              `INSERT INTO kuttappi_events (
                 sync_id, title, description, location,
                 start_millis, end_millis, category_id,
                 alarm_enabled, alarm_minutes_before,
                 notification_enabled, notification_minutes_before,
                 is_deleted, updated_at_millis
               ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13)
               ON CONFLICT (sync_id) DO UPDATE SET
                 title = EXCLUDED.title,
                 description = EXCLUDED.description,
                 location = EXCLUDED.location,
                 start_millis = EXCLUDED.start_millis,
                 end_millis = EXCLUDED.end_millis,
                 category_id = EXCLUDED.category_id,
                 alarm_enabled = EXCLUDED.alarm_enabled,
                 alarm_minutes_before = EXCLUDED.alarm_minutes_before,
                 notification_enabled = EXCLUDED.notification_enabled,
                 notification_minutes_before = EXCLUDED.notification_minutes_before,
                 is_deleted = EXCLUDED.is_deleted,
                 updated_at_millis = EXCLUDED.updated_at_millis
               WHERE EXCLUDED.updated_at_millis >= kuttappi_events.updated_at_millis`,
              [
                e.sync_id,
                e.title,
                e.description ?? "",
                e.location ?? "",
                Math.trunc(e.start_millis),
                e.end_millis == null ? null : Math.trunc(e.end_millis),
                Math.trunc(e.category_id ?? 1),
                Boolean(e.alarm_enabled),
                Math.trunc(e.alarm_minutes_before ?? 0),
                Boolean(e.notification_enabled),
                Math.trunc(e.notification_minutes_before ?? 0),
                Boolean(e.is_deleted),
                Math.trunc(e.updated_at_millis),
              ]
            );
          }
          await client.query("COMMIT");
        } catch (err) {
          await client.query("ROLLBACK");
          throw err;
        } finally {
          client.release();
        }
        return jsonResponse({ ok: true, count: items.length, server_time: Date.now() });
      }

      if (path === "/events/delete" && req.method === "POST") {
        const body = (await req.json()) as { sync_id?: string; updated_at_millis?: number };
        if (!body.sync_id) {
          return jsonResponse({ error: "sync_id required" }, 400);
        }
        const ts = Math.trunc(body.updated_at_millis ?? Date.now());
        await pool.query(
          `INSERT INTO kuttappi_events (
             sync_id, title, description, location, start_millis, is_deleted, updated_at_millis
           ) VALUES ($1, '', '', '', 0, true, $2)
           ON CONFLICT (sync_id) DO UPDATE SET
             is_deleted = true,
             updated_at_millis = EXCLUDED.updated_at_millis
           WHERE EXCLUDED.updated_at_millis >= kuttappi_events.updated_at_millis`,
          [body.sync_id, ts]
        );
        return jsonResponse({ ok: true, server_time: Date.now() });
      }

      return jsonResponse({ error: "Not found" }, 404);
    } catch (err) {
      const msg = err instanceof Error ? err.message : "Internal error";
      return jsonResponse({ error: msg }, 500);
    }
  },
};
