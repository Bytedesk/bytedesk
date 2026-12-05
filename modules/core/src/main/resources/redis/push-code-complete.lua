if redis.call('EXISTS', KEYS[1]) == 0 then
    return -1
end
local time = redis.call('TIME')
local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)
local locked = tonumber(redis.call('HGET', KEYS[1], 'lockedUntil') or '0')
local revoked = tonumber(redis.call('HGET', KEYS[1], 'revokedBefore') or '0')
if locked > now then
    return -revoked
end
-- Authorize before the database CAS; no successful attempt clears another request's budget or lock.
if ARGV[1] == '1' and tonumber(ARGV[2]) > revoked and tonumber(ARGV[3]) > now then
    return 1
end
local count = tonumber(redis.call('HGET', KEYS[1], 'count') or '0')
if count >= tonumber(ARGV[4]) then
    redis.call('HSET', KEYS[1], 'lockedUntil', now + tonumber(ARGV[5]), 'revokedBefore', now)
    redis.call('PEXPIRE', KEYS[1], ARGV[6])
    return -now
end
return 0
