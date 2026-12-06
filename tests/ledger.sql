-- Run on the disposable verification database. Rollback removes the fixtures.
BEGIN;
DO $$
DECLARE w bigint; l bigint; available int;
BEGIN
 INSERT INTO wallets DEFAULT VALUES RETURNING id INTO w;
 INSERT INTO seed_lots(wallet,kind,expires_at) VALUES(w,'promotional',now()-interval '1 second') RETURNING id INTO l;
 INSERT INTO seed_entries(lot,delta,reason,reference) VALUES(l,500,'Expiry test','test');
 SELECT COALESCE(sum(remaining),0) INTO available FROM seed_balances WHERE wallet=w AND (expires_at IS NULL OR expires_at>now());
 IF available<>0 THEN RAISE EXCEPTION 'Expired lot is spendable'; END IF;
 BEGIN
  UPDATE seed_entries SET delta=10 WHERE lot=l;
  RAISE EXCEPTION 'Mutation succeeded unexpectedly' USING ERRCODE='23514';
 EXCEPTION WHEN raise_exception THEN
  IF SQLERRM<>'financial entries are append-only' THEN RAISE; END IF;
 END;
 BEGIN
  DELETE FROM seed_entries WHERE lot=l;
  RAISE EXCEPTION 'Deletion succeeded unexpectedly' USING ERRCODE='23514';
 EXCEPTION WHEN raise_exception THEN
  IF SQLERRM<>'financial entries are append-only' THEN RAISE; END IF;
 END;
END $$;
ROLLBACK;
