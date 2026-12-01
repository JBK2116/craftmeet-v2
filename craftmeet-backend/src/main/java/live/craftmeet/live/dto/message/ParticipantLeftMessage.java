package live.craftmeet.live.dto.message;

import java.util.UUID;

/**
 * Broadcast when a participant leaves a live meeting.
 */
public record ParticipantLeftMessage(
		UUID participantId) implements Message {

	@Override
	public MessageType type() {
		return MessageType.PARTICIPANT_LEFT;
	}
}
