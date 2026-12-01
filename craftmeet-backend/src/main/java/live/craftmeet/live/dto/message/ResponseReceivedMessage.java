package live.craftmeet.live.dto.message;

import live.craftmeet.live.dto.response.ResponseResponse;

/**
 * Broadcast when a participant submits a response to a question.
 */
public record ResponseReceivedMessage(
		ResponseResponse response) implements Message {

	@Override
	public MessageType type() {
		return MessageType.RESPONSE_RECEIVED;
	}
}
