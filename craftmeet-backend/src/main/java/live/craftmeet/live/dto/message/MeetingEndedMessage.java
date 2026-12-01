package live.craftmeet.live.dto.message;

/**
 * Broadcast when a live meeting ends.
 */
public record MeetingEndedMessage() implements Message {

	@Override
	public MessageType type() {
		return MessageType.MEETING_ENDED;
	}
}
