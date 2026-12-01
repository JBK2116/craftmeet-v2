package live.craftmeet.live.dto.message;

import java.util.UUID;

/**
 * Broadcast when a participant sends a chat message in a live meeting.
 */
public record ChatReceivedMessage(
		UUID participantId,
		String content) implements Message {

	@Override
	public MessageType type() {
		return MessageType.CHAT_RECEIVED;
	}
}
