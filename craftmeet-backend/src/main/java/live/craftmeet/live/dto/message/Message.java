package live.craftmeet.live.dto.message;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * Common contract for every message broadcast between live meeting nodes.
 * Jackson polymorphic serialization writes the {@code type} discriminator,
 * mirroring the {@link MessageType} enum.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
		@JsonSubTypes.Type(value = ParticipantJoinedMessage.class, name = "PARTICIPANT_JOINED"),
		@JsonSubTypes.Type(value = ParticipantLeftMessage.class, name = "PARTICIPANT_LEFT"),
		@JsonSubTypes.Type(value = HostJoinedMessage.class, name = "HOST_JOINED"),
		@JsonSubTypes.Type(value = HostLeftMessage.class, name = "HOST_LEFT"),
		@JsonSubTypes.Type(value = MeetingStartedMessage.class, name = "MEETING_STARTED"),
		@JsonSubTypes.Type(value = MeetingEndedMessage.class, name = "MEETING_ENDED"),
		@JsonSubTypes.Type(value = ResponseReceivedMessage.class, name = "RESPONSE_RECEIVED"),
		@JsonSubTypes.Type(value = ResponseRejectedMessage.class, name = "RESPONSE_REJECTED"),
		@JsonSubTypes.Type(value = QuestionReceivedMessage.class, name = "QUESTION_RECEIVED"),
		@JsonSubTypes.Type(value = ChatReceivedMessage.class, name = "CHAT_RECEIVED")
})
public sealed interface Message
		permits ParticipantJoinedMessage, ParticipantLeftMessage, HostJoinedMessage,
		HostLeftMessage, MeetingStartedMessage, MeetingEndedMessage,
		ResponseReceivedMessage, ResponseRejectedMessage, QuestionReceivedMessage,
		ChatReceivedMessage {

	MessageType type();
}
