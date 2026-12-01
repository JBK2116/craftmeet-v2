package live.craftmeet.live.dto.message;

import java.util.UUID;

/**
 * Broadcast when the host leaves a live meeting.
 */
public record HostLeftMessage(
		UUID hostId) implements Message {

	@Override
	public MessageType type() {
		return MessageType.HOST_LEFT;
	}
}
