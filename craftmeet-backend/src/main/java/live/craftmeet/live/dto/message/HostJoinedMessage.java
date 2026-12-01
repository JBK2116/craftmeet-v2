package live.craftmeet.live.dto.message;

import java.util.UUID;

/**
 * Broadcast when the host joins a live meeting.
 */
public record HostJoinedMessage(
		UUID hostId,
		String hostName) implements Message {

	@Override
	public MessageType type() {
		return MessageType.HOST_JOINED;
	}
}
