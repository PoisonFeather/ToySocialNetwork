-- Seed script for Lab: 500k users, about 5M friendships, about 1M friend requests.
-- CAUTION: TRUNCATE deletes ALL existing data in these tables. Run it only on a test database.
-- RESTART IDENTITY is needed: the script assumes the user ids are exactly 1..500000.

BEGIN;

TRUNCATE friend_requests, friendships, users RESTART IDENTITY CASCADE;

-- 1. Users
INSERT INTO users(first_name, last_name)
SELECT 'First' || i, 'Last' || i
FROM generate_series(1, 500000) AS i;

-- 2. Friendships: random pairs, id1 < id2, duplicates skipped
INSERT INTO friendships(id1, id2, friends_from)
SELECT LEAST(a, b), GREATEST(a, b), now() - random() * interval '3 years'
FROM (SELECT 1 + floor(random() * 500000)::bigint AS a,
    1 + floor(random() * 500000)::bigint AS b
    FROM generate_series(1, 5500000)) AS pairs
WHERE a <> b
ON CONFLICT DO NOTHING;

-- 3a. APPROVED requests: 200k, each one matches an existing friendship
INSERT INTO friend_requests(from_id, to_id, status, date)
SELECT CASE WHEN flip THEN id1 ELSE id2 END,
       CASE WHEN flip THEN id2 ELSE id1 END,
       'APPROVED',
       friends_from - interval '1 day'
FROM (SELECT id1, id2, friends_from, random() < 0.5 AS flip
    FROM friendships
    ORDER BY random()
    LIMIT 200000) AS f;

-- 3b. PENDING / REJECTED requests: about 800k, only between non-friends, one per pair
INSERT INTO friend_requests(from_id, to_id, status, date)
SELECT a, b,
       CASE WHEN random() < 0.7 THEN 'PENDING' ELSE 'REJECTED' END,
       now() - random() * interval '1 year'
FROM (
    SELECT DISTINCT ON (LEAST(a, b), GREATEST(a, b)) a, b
    FROM (SELECT 1 + floor(random() * 500000)::bigint AS a,
    1 + floor(random() * 500000)::bigint AS b
    FROM generate_series(1, 820000)) AS pairs
    WHERE a <> b
    ) AS p
WHERE NOT EXISTS (SELECT 1 FROM friendships f
    WHERE f.id1 = LEAST(p.a, p.b) AND f.id2 = GREATEST(p.a, p.b));

COMMIT;

-- Indexes that correct queries need. Without them, even a correct
-- WHERE id2 = ? or WHERE to_id = ? scans the whole table.
CREATE INDEX IF NOT EXISTS friendships_id2_idx ON friendships(id2);
CREATE INDEX IF NOT EXISTS friend_requests_to_status_idx ON friend_requests(to_id, status);
CREATE INDEX IF NOT EXISTS friend_requests_from_idx ON friend_requests(from_id);

-- Refresh the planner statistics after a bulk insert.
ANALYZE users;
ANALYZE friendships;
ANALYZE friend_requests;

-- Check the counts.
SELECT (SELECT count(*) FROM users) AS users,
       (SELECT count(*) FROM friendships) AS friendships,
       (SELECT count(*) FROM friend_requests) AS requests;