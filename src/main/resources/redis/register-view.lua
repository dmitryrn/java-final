local counter_type = redis.call('TYPE', KEYS[1]).ok
local ranking_type = redis.call('TYPE', KEYS[2]).ok

if counter_type ~= 'none' and counter_type ~= 'string' then
    return redis.error_reply('Invalid view counter type')
end

if ranking_type ~= 'none' and ranking_type ~= 'zset' then
    return redis.error_reply('Invalid popularity ranking type')
end

local total_views = redis.call('INCR', KEYS[1])
redis.call('ZINCRBY', KEYS[2], 1, ARGV[1])
redis.call('EXPIRE', KEYS[2], 7200)
return total_views
