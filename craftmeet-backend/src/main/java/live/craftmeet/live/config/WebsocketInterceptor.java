package live.craftmeet.live.config;

import io.jsonwebtoken.Claims;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import live.craftmeet.authentication.jwt.InvalidJwtException;
import live.craftmeet.authentication.jwt.JwtType;
import live.craftmeet.authentication.service.JwtService;
import live.craftmeet.live.exception.ParticipantAuthenticationError;
import live.craftmeet.live.service.CacheService;
import live.craftmeet.live.service.LiveJwtService;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.WebUtils;

import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class WebsocketInterceptor implements HandshakeInterceptor {

	private static final Pattern PATH = Pattern.compile("/meetings/live/([^/]+)/(host|participant)$");
	private final CacheService cacheService;
	private final LiveJwtService liveJwtService;
	private final JwtService jwtService;

	public WebsocketInterceptor(CacheService cacheService, LiveJwtService liveJwtService, JwtService jwtService) {
		this.cacheService = cacheService;
		this.liveJwtService = liveJwtService;
		this.jwtService = jwtService;
	}

	@Override
	public boolean beforeHandshake(@NonNull ServerHttpRequest request, @NonNull ServerHttpResponse response,
			@NonNull WebSocketHandler wsHandler,
			@NonNull Map<String, Object> attributes) {
		if (!(request instanceof ServletServerHttpRequest servletRequest)) {
			response.setStatusCode(HttpStatus.BAD_REQUEST);
			return false;
		}
		HttpServletRequest httpRequest = servletRequest.getServletRequest();
		Matcher matcher = PATH.matcher(httpRequest.getRequestURI());
		if (!matcher.find()) {
			response.setStatusCode(HttpStatus.NOT_FOUND);
			return false;
		}
		// Extract the meetingId and role from the URL path
		UUID meetingIdStr = parseUUID(matcher.group(1));
		if (meetingIdStr == null) {
			response.setStatusCode(HttpStatus.BAD_REQUEST);
			return false;
		}
		String role = matcher.group(2);
		if (role.equals("host")) {
			return validateHost(meetingIdStr, httpRequest, response, attributes);
		} else {
			return validateParticipant(meetingIdStr, httpRequest, response, attributes);
		}
	}

	@Override
	public void afterHandshake(@NonNull ServerHttpRequest request, @NonNull ServerHttpResponse response,
			@NonNull WebSocketHandler wsHandler,
			@Nullable Exception exception) {

	}

	private boolean validateHost(UUID meetingId, HttpServletRequest request, ServerHttpResponse response,
			Map<String, Object> attributes) {
		Cookie cookie = WebUtils.getCookie(request, "access_token");
		if (cookie == null) {
			response.setStatusCode(HttpStatus.UNAUTHORIZED);
			return false;
		}
		String token = cookie.getValue();
		if (token == null || token.isEmpty()) {
			response.setStatusCode(HttpStatus.UNAUTHORIZED);
			return false;
		}
		try {
			Claims claims = jwtService.validate(token, JwtType.ACCESS);
			String activeMeetingHost = cacheService.getActiveMeetingHost(meetingId);
			if (activeMeetingHost == null) {
				response.setStatusCode(HttpStatus.FORBIDDEN);
				return false;
			}
			if (!activeMeetingHost.equals(claims.getSubject())) {
				response.setStatusCode(HttpStatus.FORBIDDEN);
				return false;
			}
			attributes.put("meetingId", meetingId);
			attributes.put("role", "host");
			attributes.put("userId", UUID.fromString(claims.getSubject()));
			return true;
		} catch (InvalidJwtException e) {
			response.setStatusCode(HttpStatus.UNAUTHORIZED);
			return false;
		} catch (Exception e) {
			response.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR);
			return false;
		}
	}

	private boolean validateParticipant(UUID meetingId, HttpServletRequest request, ServerHttpResponse response,
			Map<String, Object> attributes) {
		Cookie cookie = WebUtils.getCookie(request, "live_access_token");
		if (cookie == null) {
			response.setStatusCode(HttpStatus.UNAUTHORIZED);
			return false;
		}
		String token = cookie.getValue();
		if (token == null || token.isEmpty()) {
			response.setStatusCode(HttpStatus.UNAUTHORIZED);
			return false;
		}
		try {
			UUID participantId = liveJwtService.validate(token, meetingId);
			if (!cacheService.isMeetingActive(meetingId)) {
				response.setStatusCode(HttpStatus.FORBIDDEN);
				return false;
			}
			if (cacheService.isBlockedParticipantInActiveMeeting(meetingId, participantId.toString())) {
				response.setStatusCode(HttpStatus.FORBIDDEN);
				return false;
			}
			attributes.put("meetingId", meetingId);
			attributes.put("role", "participant");
			attributes.put("userId", participantId);
			return true;
		} catch (ParticipantAuthenticationError e) {
			response.setStatusCode(HttpStatus.UNAUTHORIZED);
			return false;
		} catch (Exception e) {
			response.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR);
			return false;
		}
	}

	private UUID parseUUID(String uuidStr) {
		try {
			return UUID.fromString(uuidStr);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}
