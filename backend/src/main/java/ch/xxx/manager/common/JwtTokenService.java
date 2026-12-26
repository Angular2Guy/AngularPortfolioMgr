/**
 *    Copyright 2019 Sven Loesekann
   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at
       http://www.apache.org/licenses/LICENSE-2.0
   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
 */
package ch.xxx.manager.common;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import javax.crypto.SecretKey;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AuthorizationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;

import ch.xxx.manager.common.exception.AuthenticationException;
import ch.xxx.manager.common.entity.RevokedToken;
import ch.xxx.manager.common.utils.DataHelper;
import ch.xxx.manager.common.utils.JwtUtils;
import ch.xxx.manager.common.utils.TokenSubjectRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;

@Service
public class JwtTokenService {
	private static final Logger LOG = LoggerFactory.getLogger(JwtTokenService.class);
	private final List<UserNameUuid> loggedOutUsers = new CopyOnWriteArrayList<>();
	public static final String USER_UUID = "UserUuid";

	public record UserNameUuid(String userName, String uuid) {
	}

	@Value("${security.jwt.token.secret-key}")
	private String secretKey;

	@Value("${security.jwt.token.expire-length}")
	private long validityInMilliseconds; // 1 min

	private SecretKey jwtTokenKey;

	@PostConstruct
	public void init() {
		this.jwtTokenKey = Keys
				.hmacShaKeyFor(Base64.getUrlDecoder().decode(secretKey.getBytes(StandardCharsets.ISO_8859_1)));
		;
	}

	public void updateLoggedOutUsers(List<RevokedToken> users) {
		this.loggedOutUsers.clear();
		this.loggedOutUsers
				.addAll(users.stream().map(myUser -> new UserNameUuid(myUser.getName(), myUser.getUuid())).toList());
	}

	public TokenSubjectRole getTokenUserRoles(Map<String, String> headers) {
		return JwtUtils.getTokenUserRoles(headers, this.jwtTokenKey);
	}

	public String createToken(String username, List<DataHelper.Role> roles, Optional<Date> issuedAtOpt) {
		Claims claims = Jwts.claims().subject(username).add(JwtUtils.TOKENAUTHKEY, roles.stream().filter(Objects::nonNull)
				.map(s -> new SimpleGrantedAuthority(s.getAuthority())).collect(Collectors.toList()))
				.add(JwtUtils.TOKENLASTMSGKEY, new Date().getTime()).add(JwtUtils.UUID, UUID.randomUUID().toString())
				.issuedAt(issuedAtOpt.orElse(new Date()))
				.expiration(new Date(issuedAtOpt.orElse(new Date()).getTime() + validityInMilliseconds)) .build();
		return Jwts.builder().claims(claims).signWith(this.jwtTokenKey, Jwts.SIG.HS256).compact();
	}

	public String refreshToken(String token) {
		if (!validateToken(token)) {
			throw new AuthenticationException("Invalid JWT token");
		}
		Claims claims = JwtUtils.getClaims(Optional.of(token), this.jwtTokenKey)
                .orElseThrow(() -> new AuthorizationServiceException("Invalid token claims")).getPayload();
		String newToken = Jwts.builder().claims(claims).issuedAt(new Date()).expiration(new Date(Instant.now().toEpochMilli() + validityInMilliseconds)).signWith(this.jwtTokenKey, Jwts.SIG.HS256)
				.compact();
		return newToken;
	}

	public Authentication getAuthentication(String token) {
		if (this.getAuthorities(token).stream().anyMatch(role -> role.equals(DataHelper.Role.GUEST))) {
			return new UsernamePasswordAuthenticationToken(this.getUsername(token), null);
		}
		return new UsernamePasswordAuthenticationToken(this.getUsername(token), "", this.getAuthorities(token));
	}

	public String getUsername(String token) {
		return Jwts.parser().verifyWith(this.jwtTokenKey).build().parseSignedClaims(token).getPayload()
				.getSubject();
	}

	public String getUuid(String token) {
		if (!this.validateToken(token)) {
			throw new AuthenticationException("Invalid JWT token");
		}
		return Jwts.parser().verifyWith(this.jwtTokenKey).build().parseSignedClaims(token).getPayload()
				.get(JwtUtils.UUID, String.class);
	}

	@SuppressWarnings("unchecked")
	public Collection<DataHelper.Role> getAuthorities(String token) {
		Collection<DataHelper.Role> roles = new LinkedList<>();
        Collections.addAll(roles, DataHelper.Role.values());
		Collection<Map<String, String>> rolestrs = (Collection<Map<String, String>>) Jwts.parser().verifyWith(this.jwtTokenKey).build().parseSignedClaims(token).getPayload().get(JwtUtils.TOKENAUTHKEY);
		return rolestrs.stream()
				.map(str -> roles.stream().filter(r -> r.name().equals(str.getOrDefault(JwtUtils.AUTHORITY, "")))
						.findFirst().orElse(DataHelper.Role.GUEST))
				.collect(Collectors.toList());
	}

	public Optional<String> resolveToken(HttpServletRequest req) {
		String bearerToken = req.getHeader(JwtUtils.AUTHORIZATION);
		Optional<String> tokenOpt = resolveToken(bearerToken);
		return tokenOpt;
	}

	public Optional<String> resolveToken(String bearerToken) {
		if (bearerToken != null && bearerToken.startsWith(JwtUtils.BEARER)) {
			return Optional.of(bearerToken.substring(7, bearerToken.length()));
		}
		return Optional.empty();
	}

	public boolean validateToken(String token) {
		try {
			Jws<Claims> claimsJws = Jwts.parser().verifyWith(this.jwtTokenKey).build().parseSignedClaims(token);
			String subject = Optional.ofNullable(claimsJws.getPayload().getSubject())
					.orElseThrow(() -> new AuthenticationException("Invalid JWT token"));
			String uuid = Optional.ofNullable(claimsJws.getPayload().get(JwtUtils.UUID, String.class))
					.orElseThrow(() -> new AuthenticationException("Invalid JWT token"));
			// LOG.info("Subject: {}, Uuid: {}, LoggedOutUsers: {}", subject, uuid,
			// JwtTokenService.loggedOutUsers.size());
			return this.loggedOutUsers.stream().noneMatch(
					myUserName -> subject.equalsIgnoreCase(myUserName.userName()) && uuid.equals(myUserName.uuid()));
		} catch (JwtException | IllegalArgumentException e) {
			throw new AuthenticationException("Expired or invalid JWT token", e);
		}
	}

}