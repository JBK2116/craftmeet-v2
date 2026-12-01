package live.craftmeet.live.dto.message;

import java.util.UUID;

/**
 * Broadcast when a participant joins a live meeting.
 */
public record ParticipantJoinedMessage(
		UUID participantId,
		String participantName) implements Message {

	@Override
	public MessageType type() {
		return MessageType.PARTICIPANT_JOINED;
	}
}
