ALTER TABLE profiles ADD COLUMN username VARCHAR(24);
UPDATE profiles SET username = CASE
  WHEN lower(name) IN ('ananya', 'dev') AND user_id IN (SELECT id FROM accounts WHERE demo_pool) THEN lower(name)
  ELSE left(regexp_replace(lower(name), '[^a-z0-9_]', '', 'g'), 14) || '_' || user_id
END
WHERE username IS NULL;
UPDATE profiles SET username = 'user_' || user_id WHERE length(username) < 3;
ALTER TABLE profiles ALTER COLUMN username SET NOT NULL;
ALTER TABLE profiles ADD CONSTRAINT profiles_username_format CHECK (username ~ '^[a-z0-9_]{3,24}$');
ALTER TABLE profiles ADD CONSTRAINT profiles_username_unique UNIQUE (username);
