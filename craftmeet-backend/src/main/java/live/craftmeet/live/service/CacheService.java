package live.craftmeet.live.service;

import live.craftmeet.live.dto.response.ResponseResponse;
import org.redisson.api.*;
import org.redisson.client.codec.StringCodec;
import org.redisson.codec.JsonJackson3Codec;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Manages the Redis cache for active meetings. A meeting's data keys share a
 * hashtag, so they map to the same Redis Cluster slot.
 */
@Service
public class CacheService {

	private static final String ACTIVE_MEETINGS_PREFIX = "meetings:active:";
	private static final String RESPONSES_PREFIX = "responses:active:";
	private static final String BLOCKED_PARTICIPANTS_PREFIX = "blocked-participants:active:";
	private static final String PARTICIPANT_NAMES_PREFIX = "participant-names:active:";
	private static final String ACTIVE_CONNECTIONS_PREFIX = "connections:active:";

	private static final String START_MEETING_SCRIPT = """
			if redis.call('EXISTS', KEYS[1]) == 0 then
			    return 0
			end
			redis.call('HSET', KEYS[1], ARGV[1], ARGV[2], ARGV[3], ARGV[4])
			local ttlMs = tonumber(ARGV[5])
			if ttlMs >= 0 and redis.call('PTTL', KEYS[1]) == -1 then
			    redis.call('PEXPIRE', KEYS[1], ttlMs)
			end
			return 1
			""";

	private static final String ADD_RESPONSE_SCRIPT = """
			local expiresAt = redis.call('PEXPIRETIME', KEYS[1])
			if expiresAt == -2 then
			    return 0
			end
			redis.call('RPUSH', KEYS[2], ARGV[1])
			if expiresAt > 0 then
			    redis.call('PEXPIREAT', KEYS[2], expiresAt)
			end
			return 1
			""";

	private static final String ADD_BLOCKED_PARTICIPANT_SCRIPT = """
			local expiresAt = redis.call('PEXPIRETIME', KEYS[1])
			if expiresAt == -2 then
			    return 0
			end
			redis.call('SADD', KEYS[2], ARGV[1])
			if expiresAt > 0 then
			    redis.call('PEXPIREAT', KEYS[2], expiresAt)
			end
			return 1
			""";

	private static final String ADD_PARTICIPANT_NAME_SCRIPT = """
			local expiresAt = redis.call('PEXPIRETIME', KEYS[1])
			if expiresAt == -2 then
			    return 0
			end
			local existed = redis.call('HEXISTS', KEYS[2], ARGV[1])
			redis.call('HINCRBY', KEYS[2], ARGV[1], 1)
			if expiresAt > 0 then
			    redis.call('PEXPIREAT', KEYS[2], expiresAt)
			end
			if existed == 1 then
			    return 0
			end
			return 1
			""";

	private static final String ADD_ACTIVE_CONNECTION_SCRIPT = """
			local expiresAt = redis.call('PEXPIRETIME', KEYS[1])
			if expiresAt == -2 then
			    return -1
			end
			local added = redis.call('SADD', KEYS[2], ARGV[1])
			if added == 0 then
			    return 0
			end
			if expiresAt > 0 then
			    redis.call('PEXPIREAT', KEYS[2], expiresAt)
			end
			return 1
			""";

	private static final JsonJackson3Codec JSON_JACKSON_CODEC = new JsonJackson3Codec();
	private static final StringCodec STRING_CODEC = new StringCodec();
	private static final BatchOptions ATOMIC_BATCH_OPTIONS = BatchOptions.defaults()
			.executionMode(BatchOptions.ExecutionMode.REDIS_WRITE_ATOMIC);

	private final RedissonClient redissonClient;

	/**
	 * Creates the cache service.
	 *
	 * @param redissonClient
	 *                           the client used to access Redis
	 */
	public CacheService(RedissonClient redissonClient) {
		this.redissonClient = redissonClient;
	}

	/**
	 * Builds a key using the meeting identifier as its Redis Cluster hashtag.
	 *
	 * @param prefix
	 *                      the key prefix
	 * @param meetingId
	 *                      the meeting identifier
	 * @return the prefix followed by the identifier in braces
	 */
	private static String key(String prefix, UUID meetingId) {
		return prefix + "{" + meetingId + "}";
	}

	/**
	 * Returns a meeting map bound to a batch.
	 *
	 * @param batch
	 *                      the Redis batch
	 * @param meetingId
	 *                      the meeting identifier
	 * @return the asynchronous meeting map
	 */
	private RMapAsync<String, Object> getMeetingMapAsync(RBatch batch, UUID meetingId) {
		return batch.getMap(key(ACTIVE_MEETINGS_PREFIX, meetingId), JSON_JACKSON_CODEC);
	}

	/**
	 * Returns a meeting map.
	 *
	 * @param meetingId
	 *                      the meeting identifier
	 * @return the meeting map
	 */
	private RMap<String, Object> getMeetingMap(UUID meetingId) {
		return redissonClient.getMap(key(ACTIVE_MEETINGS_PREFIX, meetingId), JSON_JACKSON_CODEC);
	}

	/**
	 * Gets the set of active WebSocket connection identifiers for a given meeting.
	 * 
	 * @param meetingId
	 *                      the meeting identifier
	 * @return The set of active WebSocket connection identifiers for the specified
	 *         meeting.
	 */
	private RSet<String> getActiveConnections(UUID meetingId) {
		return redissonClient.getSet(key(ACTIVE_CONNECTIONS_PREFIX, meetingId), STRING_CODEC);
	}

	/**
	 * Atomically stores the host identifier and sets the meeting's time-to-live.
	 * Other fields in an existing meeting entry are retained.
	 *
	 * @param meetingId
	 *                      the meeting identifier
	 * @param hostId
	 *                      the host identifier
	 * @param ttl
	 *                      the time-to-live for the meeting entry
	 */
	public void createActiveMeeting(UUID meetingId, UUID hostId, Duration ttl) {
		RBatch batch = redissonClient.createBatch(ATOMIC_BATCH_OPTIONS);
		RMapAsync<String, Object> meetingMap = getMeetingMapAsync(batch, meetingId);

		meetingMap.putAsync("hostId", hostId);
		meetingMap.expireAsync(ttl);
		batch.execute();
	}

	/**
	 * Retrieves the host identifier for an active meeting.
	 * 
	 * @param meetingId
	 *                      The UUID of the meeting for which to retrieve the host
	 *                      identifier.
	 * @return The host identifier as a String, or null if the meeting does not
	 *         exist or the host identifier is not set.
	 */
	public String getActiveMeetingHost(UUID meetingId) {
		RMap<String, Object> meetingMap = getMeetingMap(meetingId);
		Object hostIdObj = meetingMap.get("hostId");
		if (hostIdObj instanceof String hostIdStr) {
			return hostIdStr;
		}
		return null;
	}

	/**
	 * Atomically sets the current question and start time if the meeting entry
	 * exists. Applies the time-to-live only if one is supplied and the entry has no
	 * expiration.
	 *
	 * @param meetingId
	 *                       the meeting identifier
	 * @param questionId
	 *                       the current question identifier
	 * @param ttl
	 *                       the non-negative time-to-live, or null to leave
	 *                       expiration unchanged
	 * @throws ArithmeticException
	 *                                 if the time-to-live in milliseconds does not
	 *                                 fit in an int
	 */
	public void startActiveMeeting(UUID meetingId, UUID questionId, Duration ttl) {
		String meetingKey = key(ACTIVE_MEETINGS_PREFIX, meetingId);
		// Integer keeps the JSON a plain number
		int ttlMs = ttl == null ? -1 : Math.toIntExact(ttl.toMillis());

		redissonClient.getScript(JSON_JACKSON_CODEC).eval(
				meetingKey,
				RScript.Mode.READ_WRITE,
				START_MEETING_SCRIPT,
				RScript.ReturnType.BOOLEAN,
				List.of(meetingKey),
				"currentQuestionId", questionId,
				"startedAt", Instant.now(),
				ttlMs);
	}

	/**
	 * Atomically updates the current question if that field already exists.
	 *
	 * @param meetingId
	 *                       the meeting identifier
	 * @param questionId
	 *                       the new question identifier
	 */
	public void setActiveMeetingQuestion(UUID meetingId, UUID questionId) {
		getMeetingMap(meetingId).fastPutIfExists("currentQuestionId", questionId);
	}

	/**
	 * Atomically appends a response if the meeting entry exists. If the meeting has
	 * an expiration, the response list receives the same expiration time.
	 *
	 * @param meetingId
	 *                      the meeting identifier
	 * @param response
	 *                      the response to append
	 */
	public void addResponseToActiveMeeting(UUID meetingId, ResponseResponse response) {
		String meetingKey = key(ACTIVE_MEETINGS_PREFIX, meetingId);

		redissonClient.getScript(JSON_JACKSON_CODEC).eval(
				meetingKey,
				RScript.Mode.READ_WRITE,
				ADD_RESPONSE_SCRIPT,
				RScript.ReturnType.BOOLEAN,
				List.of(meetingKey, key(RESPONSES_PREFIX, meetingId)),
				response);
	}

	/**
	 * Retrieves the cached responses for a meeting.
	 *
	 * @param meetingId
	 *                      the meeting identifier
	 * @return the responses, or an empty list if none are cached
	 */
	public List<ResponseResponse> getResponsesForActiveMeeting(UUID meetingId) {
		RList<ResponseResponse> responsesList = redissonClient.getList(key(RESPONSES_PREFIX, meetingId),
				JSON_JACKSON_CODEC);
		return responsesList.readAll();
	}

	/**
	 * Adds a WebSocket connection identifier to the set of active connections for a
	 * meeting
	 * 
	 * @param meetingId
	 *                         The meeting identifier
	 * @param connectionId
	 *                         The connection identifier to add
	 * @return The result of the operation: 1 if the connection was added, 0 if it
	 *         was already present, and -1 if the meeting entry does not exist
	 */
	public long addActiveConnection(UUID meetingId, String connectionId) {
		String meetingKey = key(ACTIVE_MEETINGS_PREFIX, meetingId);

		return redissonClient.getScript(STRING_CODEC).eval(
				meetingKey,
				RScript.Mode.READ_WRITE,
				ADD_ACTIVE_CONNECTION_SCRIPT,
				RScript.ReturnType.LONG,
				List.of(meetingKey, key(ACTIVE_CONNECTIONS_PREFIX, meetingId)),
				connectionId);
	}

	/**
	 * Atomically blocks a participant if the meeting entry exists. If the meeting
	 * has an expiration, the blocked participants set receives the same expiration
	 * time.
	 *
	 * @param meetingId
	 *                          the meeting identifier
	 * @param participantId
	 *                          the participant identifier
	 */
	public void addBlockedParticipantToActiveMeeting(UUID meetingId, String participantId) {
		String meetingKey = key(ACTIVE_MEETINGS_PREFIX, meetingId);

		redissonClient.getScript(JSON_JACKSON_CODEC).eval(
				meetingKey,
				RScript.Mode.READ_WRITE,
				ADD_BLOCKED_PARTICIPANT_SCRIPT,
				RScript.ReturnType.BOOLEAN,
				List.of(meetingKey, key(BLOCKED_PARTICIPANTS_PREFIX, meetingId)),
				participantId);
	}

	/**
	 * Adds the given participant name to the active meeting identified by the
	 * specified meeting identifier.
	 *
	 * @param meetingId
	 *                            the identifier of the active meeting to which the
	 *                            participant name is added
	 * @param participantName
	 *                            the name of the participant to add to the active
	 *                            meeting
	 * @return true if the participant name was added to the active meeting, false
	 *         if it was already present
	 */
	public boolean addParticipantNameToActiveMeeting(UUID meetingId, String participantName) {
		String meetingKey = key(ACTIVE_MEETINGS_PREFIX, meetingId);

		return redissonClient.getScript(JSON_JACKSON_CODEC).eval(
				meetingKey,
				RScript.Mode.READ_WRITE,
				ADD_PARTICIPANT_NAME_SCRIPT,
				RScript.ReturnType.BOOLEAN,
				List.of(meetingKey, key(PARTICIPANT_NAMES_PREFIX, meetingId)),
				participantName);
	}

	/**
	 * Checks whether a participant is in a meeting's blocked participants set.
	 *
	 * @param meetingId
	 *                          the meeting identifier
	 * @param participantId
	 *                          the participant identifier
	 * @return true if the participant is in the set, false otherwise
	 */
	public boolean isBlockedParticipantInActiveMeeting(UUID meetingId, String participantId) {
		RSet<String> blockedParticipants = redissonClient.getSet(key(BLOCKED_PARTICIPANTS_PREFIX, meetingId),
				JSON_JACKSON_CODEC);
		return blockedParticipants.contains(participantId);
	}

	/**
	 * Returns the count associated with the specified participant name in the
	 * active meeting.
	 *
	 * @param meetingId
	 *                            the identifier of the meeting to check
	 * @param participantName
	 *                            the participant name to look up in the active
	 *                            meeting
	 * @return the count associated with the participant name, or 0 if the
	 *         participant name is not present
	 */
	public int getParticipantNameCountInActiveMeeting(UUID meetingId, String participantName) {
		RMap<String, Integer> participantNames = redissonClient.getMap(key(PARTICIPANT_NAMES_PREFIX, meetingId),
				JSON_JACKSON_CODEC);
		return participantNames.getOrDefault(participantName, 0);
	}

	/**
	 * Atomically removes a WebSocket connection identifier from the set of active
	 * connections for a meeting.
	 * <p>
	 * If the meeting entry does not exist, this operation has no effect.
	 * 
	 * @param meetingId
	 *                         The meeting identifier
	 * @param connectionId
	 *                         The connection identifier to remove
	 */
	public void removeActiveConnectionFromMeeting(UUID meetingId, String connectionId) {
		RSet<String> activeConnections = getActiveConnections(meetingId);
		activeConnections.remove(connectionId);
	}

	/**
	 * Checks whether a WebSocket connection identifier is present in the set of
	 * active connections for a meeting.
	 *
	 * @param meetingId
	 *                         The meeting identifier
	 * @param connectionId
	 *                         The connection identifier to check
	 * @return true if the connection identifier is present, false otherwise
	 */
	public boolean hasActiveConnection(UUID meetingId, String connectionId) {
		RSet<String> activeConnections = getActiveConnections(meetingId);
		return activeConnections.contains(connectionId);
	}

	/**
	 * Atomically deletes the meeting entry, responses, blocked users and
	 * participant names.
	 * 
	 * @param meetingId
	 *                      the meeting identifier
	 */
	public void clearActiveMeeting(UUID meetingId) {
		RBatch batch = redissonClient.createBatch(ATOMIC_BATCH_OPTIONS);
		getMeetingMapAsync(batch, meetingId).deleteAsync();
		batch.getList(key(RESPONSES_PREFIX, meetingId), JSON_JACKSON_CODEC).deleteAsync();
		batch.getSet(key(BLOCKED_PARTICIPANTS_PREFIX, meetingId), JSON_JACKSON_CODEC).deleteAsync();
		batch.getMap(key(PARTICIPANT_NAMES_PREFIX, meetingId), JSON_JACKSON_CODEC).deleteAsync();
		batch.getMap(key(ACTIVE_CONNECTIONS_PREFIX, meetingId), STRING_CODEC).deleteAsync();
		batch.execute();
	}

	/**
	 * Checks whether a meeting entry exists in the cache, whether or not the
	 * meeting has been started.
	 *
	 * @param meetingId
	 *                      the meeting identifier
	 * @return true if the entry exists, false otherwise
	 */
	public boolean isMeetingActive(UUID meetingId) {
		return getMeetingMap(meetingId).isExists();
	}

}
