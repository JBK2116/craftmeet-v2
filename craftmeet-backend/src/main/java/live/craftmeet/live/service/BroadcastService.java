package live.craftmeet.live.service;

import java.util.UUID;

import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.redisson.api.listener.MessageListener;
import org.redisson.codec.JsonJackson3Codec;
import org.springframework.stereotype.Service;

import live.craftmeet.live.dto.message.Message;

/**
 * Publishes and receives live meeting events over Redisson pub/sub topics.
 * Each meeting has two channels, keyed by meeting identifier: the host channel
 * (the host listens; participants publish to reach the host) and the
 * participant channel (participants listen; the host publishes to reach them).
 */
@Service
public class BroadcastService {

    private static final JsonJackson3Codec CODEC = new JsonJackson3Codec();
    private final RedissonClient redissonService;
    private static final String HOST_BROADCAST_CHANNEL_PREFIX = "broadcast:host:";
    private static final String PARTICIPANT_BROADCAST_CHANNEL_PREFIX = "broadcast:participant:";

    /**
     * Creates the broadcast service.
     *
     * @param redissonService the client used to publish and subscribe to topics
     */
    public BroadcastService(RedissonClient redissonService) {
        this.redissonService = redissonService;
    }

    /**
     * Returns the host channel topic for the given meeting.
     *
     * @param meetingId the meeting identifier
     * @return the host broadcast topic
     */
    private RTopic getHostBroadcastTopic(UUID meetingId) {
        return redissonService.getTopic(HOST_BROADCAST_CHANNEL_PREFIX + meetingId, CODEC);
    }

    /**
     * Returns the participant channel topic for the given meeting.
     *
     * @param meetingId the meeting identifier
     * @return the participant broadcast topic
     */
    private RTopic getParticipantBroadcastTopic(UUID meetingId) {
        return redissonService.getTopic(PARTICIPANT_BROADCAST_CHANNEL_PREFIX + meetingId, CODEC);
    }

    /**
     * Registers a listener on the host channel for the given meeting.
     * <p>
     * The host subscribes here to receive messages published by participants.
     *
     * @param meetingId the meeting identifier
     * @param listener  the callback invoked for each incoming message
     * @return the listener identifier used to remove this registration
     */
    public int subscribeAsHost(UUID meetingId, MessageListener<Message> listener) {
        return getHostBroadcastTopic(meetingId).addListener(Message.class, listener);
    }

    /**
     * Registers a listener on the participant channel for the given meeting.
     * <p>
     * Participants subscribe here to receive messages published by the host.
     *
     * @param meetingId the meeting identifier
     * @param listener  the callback invoked for each incoming message
     * @return the listener identifier used to remove this registration
     */
    public int subscribeAsParticipant(UUID meetingId, MessageListener<Message> listener) {
        return getParticipantBroadcastTopic(meetingId).addListener(Message.class, listener);
    }

    /**
     * Removes a previously registered host-channel listener for the given meeting.
     *
     * @param meetingId  the meeting identifier
     * @param listenerId the identifier returned by {@link #subscribeAsHost}
     */
    public void unsubscribeAsHost(UUID meetingId, int listenerId) {
        getHostBroadcastTopic(meetingId).removeListener(listenerId);
    }

    /**
     * Removes a previously registered participant-channel listener for the given
     * meeting.
     *
     * @param meetingId  the meeting identifier
     * @param listenerId the identifier returned by {@link #subscribeAsParticipant}
     */
    public void unsubscribeAsParticipant(UUID meetingId, int listenerId) {
        getParticipantBroadcastTopic(meetingId).removeListener(listenerId);
    }

    /**
     * Publishes a message to the host channel for the given meeting.
     * <p>
     * Participants publish here to send messages to the host.
     *
     * @param meetingId the meeting identifier
     * @param message   the message to broadcast
     */
    public void publishToHost(UUID meetingId, Message message) {
        getHostBroadcastTopic(meetingId).publish(message);
    }

    /**
     * Publishes a message to the participant channel for the given meeting.
     * <p>
     * The host publishes here to send messages to participants.
     *
     * @param meetingId the meeting identifier
     * @param message   the message to broadcast
     */
    public void publishToParticipants(UUID meetingId, Message message) {
        getParticipantBroadcastTopic(meetingId).publish(message);
    }

}
