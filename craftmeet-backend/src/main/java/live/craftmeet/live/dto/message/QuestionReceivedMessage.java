package live.craftmeet.live.dto.message;

import live.craftmeet.meeting.dto.question.QuestionResponse;

/**
 * Broadcast when the host publishes a question to a live meeting.
 */
public record QuestionReceivedMessage(
		QuestionResponse question) implements Message {

	@Override
	public MessageType type() {
		return MessageType.QUESTION_RECEIVED;
	}
}
