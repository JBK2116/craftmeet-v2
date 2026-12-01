package live.craftmeet.live.dto.message;

import java.util.UUID;

/**
 * Broadcast when a participant's response is rejected.
 */
public record ResponseRejectedMessage(
		UUID questionId,
		UUID participantId) implements Message {

	@Override
	public MessageType type() {
		return MessageType.RESPONSE_REJECTED;
	}
}
