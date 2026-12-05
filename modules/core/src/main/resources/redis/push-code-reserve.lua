local time = redis.call('TIME')
local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)
local locked = tonumber(redis.call('HGET', KEYS[1], 'lockedUntil') or '0')
local revoked = tonumber(redis.call('HGET', KEYS[1], 'revokedBefore') or '0')
if locked > now then
    return -revoked
end
local window = tonumber(redis.call('HGET', KEYS[1], 'windowUntil') or '0')
local count = tonumber(redis.call('HGET', KEYS[1], 'count') or '0')
if window <= now then
    count = 0
    redis.call('HSET', KEYS[1], 'windowUntil', now + tonumber(ARGV[2]))
end
if count >= tonumber(ARGV[1]) then
    redis.call('HSET', KEYS[1], 'lockedUntil', now + tonumber(ARGV[2]), 'revokedBefore', now)
    redis.call('PEXPIRE', KEYS[1], ARGV[3])
    return -now
end
redis.call('HSET', KEYS[1], 'count', count + 1)
redis.call('PEXPIRE', KEYS[1], ARGV[3])
return now
