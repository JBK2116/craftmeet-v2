package live.craftmeet.live.dto.message;

/**
 * Broadcast when a live meeting starts.
 */
public record MeetingStartedMessage() implements Message {

	@Override
	public MessageType type() {
		return MessageType.MEETING_STARTED;
	}
}
