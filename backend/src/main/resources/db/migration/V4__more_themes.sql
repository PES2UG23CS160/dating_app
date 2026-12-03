ALTER TABLE list_invitations DROP CONSTRAINT IF EXISTS list_invitations_theme_check;
ALTER TABLE list_invitations ADD CONSTRAINT list_invitations_theme_check CHECK (theme IN ('music','food','quiet','books','movies','games'));
