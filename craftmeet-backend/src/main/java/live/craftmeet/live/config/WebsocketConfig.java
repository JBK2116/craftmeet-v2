package live.craftmeet.live.config;

import live.craftmeet.live.HostHandler;
import live.craftmeet.live.ParticipantHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebsocketConfig implements WebSocketConfigurer {

	private final HostHandler hostHandler;
	private final ParticipantHandler participantHandler;
	private final String frontendUrl;

	public WebsocketConfig(HostHandler hostHandler, ParticipantHandler participantHandler,
			@Value("${frontend.url}") String frontendUrl) {
		this.hostHandler = hostHandler;
		this.participantHandler = participantHandler;
		this.frontendUrl = frontendUrl;
	}

	@Override
	public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
		registry.addHandler(hostHandler, "/meetings/live/*/host").setAllowedOrigins(frontendUrl);
		registry.addHandler(participantHandler, "/meetings/live/*/participant").setAllowedOrigins(frontendUrl);
	}
}
