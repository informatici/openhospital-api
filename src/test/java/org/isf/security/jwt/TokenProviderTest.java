/*
 * Open Hospital (www.open-hospital.org)
 * Copyright © 2006-2026 Informatici Senza Frontiere (info@informaticisenzafrontiere.org)
 *
 * Open Hospital is a free and open source software for healthcare data management.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * https://www.gnu.org/licenses/gpl-3.0-standalone.html
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package org.isf.security.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.security.Key;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.List;

import org.assertj.core.data.Offset;
import org.isf.OpenHospitalApiApplication;
import org.isf.menu.manager.UserBrowsingManager;
import org.isf.permissions.manager.PermissionManager;
import org.isf.permissions.model.Permission;
import org.isf.utils.exception.OHException;
import org.isf.utils.exception.OHServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;

@SpringBootTest(classes = OpenHospitalApiApplication.class)
class TokenProviderTest {

	@Autowired
	private TokenProvider tokenProvider;

	@MockitoBean
	private UserBrowsingManager userManager;

	@MockitoBean
	protected PermissionManager permissionManager;

	@BeforeEach
	void setUp() {
		tokenProvider.init();
	}

	@Test
	void generateJwtToken_shouldSetSubjectAndAuthorities() throws NoSuchFieldException, IllegalAccessException {
		Authentication authentication = createAuthentication();
		Key key = extractKeyFromTokenProvider();

		// Generate token
		String token = tokenProvider.generateJwtToken(authentication, false);

		// Get Claims from token
		Claims claims = Jwts.parserBuilder().setSigningKey(key).build().parseClaimsJws(token).getBody();

		// Assert the claims
		assertThat(claims.getSubject()).isEqualTo("testuser");
		assertThat(claims.get("auth")).isEqualTo("ROLE_USER");
	}

	@Test
	void generateJwtToken_shouldAddMustChangePasswordClaim_whenPasswordMustChange() {
		Authentication authentication = createAuthentication();

		// Generate token for a user that must change the password (OP-896)
		String token = tokenProvider.generateJwtToken(authentication, false, true);

		// The claim is present and the dedicated getter reads it back
		Claims claims = tokenProvider.getAllClaimsFromToken(token);
		assertThat(claims.get("mustChangePassword", Boolean.class)).isTrue();
		assertThat(tokenProvider.getMustChangePasswordFromToken(token)).isTrue();
	}

	@Test
	void generateJwtToken_shouldNotAddMustChangePasswordClaim_whenPasswordNeedNotChange() {
		Authentication authentication = createAuthentication();

		// Generate token for a user that does not need to change the password (OP-896)
		String token = tokenProvider.generateJwtToken(authentication, false, false);

		// The claim is not added at all and the dedicated getter returns false
		Claims claims = tokenProvider.getAllClaimsFromToken(token);
		assertThat(claims).doesNotContainKey("mustChangePassword");
		assertThat(tokenProvider.getMustChangePasswordFromToken(token)).isFalse();
	}

	@Test
	void generateJwtToken_shouldNotRequirePasswordChange_whenFlagIsOmitted() {
		Authentication authentication = createAuthentication();

		// The two arguments overload must never add the claim (OP-896)
		String token = tokenProvider.generateJwtToken(authentication, false);

		assertThat(tokenProvider.getMustChangePasswordFromToken(token)).isFalse();
	}

	@Test
	void validateToken_shouldReturnValid_whenTokenIsValid() {
		Authentication authentication = createAuthentication();

		// Generate token
		String token = tokenProvider.generateJwtToken(authentication, false);

		// Validate the token using tokenProvider
		TokenValidationResult result = tokenProvider.validateToken(token);

		// Assert that the token is valid
		assertThat(result).isEqualTo(TokenValidationResult.VALID);
	}

	@Test
	void isTokenExpired_shouldReturnFalse_whenExpirationIsInTheFuture() {
		String validToken = "valid.jwt.token"; // valid token it must contain two dots "."

		// Spy on the real TokenProvider so that the actual code is executed, except the mocked method
		TokenProvider tokenProvider = spy(new TokenProvider());

		// Mock to return a future expiration date
		Date futureDate = new Date(System.currentTimeMillis() + 100000);
		doReturn(futureDate).when(tokenProvider).getExpirationDateFromToken(validToken);

		// Check if expired
		Boolean isExpired = tokenProvider.isTokenExpired(validToken);

		// Assert that the token is NOT expired
		assertThat(isExpired).isFalse();
	}

	@Test
	void validateToken_shouldReturnExpired_whenTokenIsExpired() throws Exception {
		Key key = extractKeyFromTokenProvider();

		// Create an expired token by setting the expiration date in the past
		String expiredToken = Jwts.builder()
						.setSubject("testuser")
						.claim("auth", "ROLE_USER")
						.signWith(key, SignatureAlgorithm.HS512)
						.setExpiration(new Date(System.currentTimeMillis() - 1000))
						.compact();

		// Validate the expired token
		TokenValidationResult result = tokenProvider.validateToken(expiredToken);

		// Assert that the token is expired
		assertThat(result).isEqualTo(TokenValidationResult.EXPIRED);
	}

	@Test
	void validateToken_shouldReturnMalformed_whenTokenIsMalformed() {
		String malformedToken = "malformed.token"; // valid token it must contain two dots "."

		// Validate the token using tokenProvider
		TokenValidationResult result = tokenProvider.validateToken(malformedToken);

		assertThat(result).isEqualTo(TokenValidationResult.MALFORMED);
	}

	@Test
	void validateToken_shouldReturnInvalidSignature_whenSignatureIsInvalid() {
		String invalidSignatureToken = "eyJhbGciOiJIUzI1NiJ9.MISSING_PART.HMAC_SIGNATURE";

		// Validate the token using tokenProvider
		TokenValidationResult result = tokenProvider.validateToken(invalidSignatureToken);

		assertThat(result).isEqualTo(TokenValidationResult.INVALID_SIGNATURE);
	}

	@Test
	void validateToken_shouldReturnUnsupported_whenTokenIsSignedWithRsa() throws Exception {
		KeyPair keyPair = generateRsaKeyPair("RSA");

		// Create a JWT token signed with RS256 (RSA algorithm) instead of HS512
		String unsupportedToken = Jwts.builder()
						.setSubject("testuser")
						.signWith(keyPair.getPrivate(), SignatureAlgorithm.RS256)
						.compact();

		// Validate the token using tokenProvider
		TokenValidationResult result = tokenProvider.validateToken(unsupportedToken);

		assertThat(result).isEqualTo(TokenValidationResult.UNSUPPORTED);
	}

	@Test
	void validateToken_shouldReturnEmptyClaims_whenClaimsAreEmpty() throws Exception {
		Key key = extractKeyFromTokenProvider();

		// Create a token with empty claims
		String emptyClaimsToken = Jwts.builder()
						.setSubject("") // Set empty subject (claims are present but empty)
						.claim("auth", "") // Set empty authority claims
						.signWith(key, SignatureAlgorithm.HS512)
						.compact();

		// Validate the token using tokenProvider
		TokenValidationResult result = tokenProvider.validateToken(emptyClaimsToken);

		assertThat(result).isEqualTo(TokenValidationResult.EMPTY_CLAIMS);
	}

	@Test
	void getAuthentication_shouldReturnDatabaseAuthorities_whenTokenHasOthers() throws Exception {
		Authentication authentication = new UsernamePasswordAuthenticationToken("testuser", "password",
						List.of(new SimpleGrantedAuthority("users.delete")));
		mockDatabaseAuthorities("testuser", "patients.read");

		// Generate token
		String token = tokenProvider.generateJwtToken(authentication, false);

		// Retrieve Authentication object from token
		Authentication result = tokenProvider.getAuthentication(token);

		// Verify that the result is of the correct type and has the expected details
		assertThat(result).isInstanceOf(UsernamePasswordAuthenticationToken.class);

		UsernamePasswordAuthenticationToken authToken = (UsernamePasswordAuthenticationToken) result;

		// Check principal
		assertThat(((User) authToken.getPrincipal()).getUsername()).isEqualTo("testuser");

		// Check authorities
		Collection< ? extends GrantedAuthority> resultAuthorities = authToken.getAuthorities();
		assertThat(resultAuthorities).extracting(GrantedAuthority::getAuthority).containsExactly("patients.read");

		// Check credentials
		assertThat(authToken.getCredentials()).isEqualTo(token);
	}

	@Test
	void getAuthentication_shouldReturnDatabaseAuthorities_whenTokenHasNoAuthorities() throws Exception {
		Key key = extractKeyFromTokenProvider();
		String token = Jwts.builder().setSubject("testuser").signWith(key, SignatureAlgorithm.HS512).compact();
		mockDatabaseAuthorities("testuser", "patients.read");

		Authentication result = tokenProvider.getAuthentication(token);

		assertThat(result.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("patients.read");
	}

	@Test
	void setJwtParser_shouldNotThrow() {
		JwtParser mockJwtParser = mock(JwtParser.class);
		tokenProvider.setJwtParser(mockJwtParser);
	}

	@Test
	void getUsernameFromToken_shouldReturnUsername() {
		Authentication authentication = createAuthentication();

		// Generate token
		String token = tokenProvider.generateJwtToken(authentication, false);
		String username = tokenProvider.getUsernameFromToken(token);

		assertThat(username).isEqualTo("testuser");
	}

	@Test
	void getAllClaimsFromToken_shouldReturnClaimsWithSubject() {
		Authentication authentication = createAuthentication();

		// Generate token
		String token = tokenProvider.generateJwtToken(authentication, false);
		Claims claims = tokenProvider.getAllClaimsFromToken(token);

		assertThat(claims).isNotNull();
		assertThat(claims.getSubject()).isEqualTo("testuser");
	}

	@Test
	void getExpirationDateFromToken_shouldReturnFutureDate() {
		Authentication authentication = createAuthentication();

		// Generate token
		String token = tokenProvider.generateJwtToken(authentication, false);
		Date expirationDate = tokenProvider.getExpirationDateFromToken(token);

		assertThat(expirationDate).isNotNull();
		assertThat(expirationDate).isAfter(new Date());
	}

	@Test
	void getClaimFromToken_shouldReturnRequestedClaim() {
		Authentication authentication = createAuthentication();

		// Generate token
		String token = tokenProvider.generateJwtToken(authentication, false);

		// Get claim from token
		String subject = tokenProvider.getClaimFromToken(token, Claims::getSubject);

		// Assert the claim
		assertThat(subject).isEqualTo("testuser");
	}

	@Test
	void isTokenExpired_shouldReturnTrue_whenTokenIsExpired() throws Exception {
		Authentication authentication = createAuthentication();
		Key key = extractKeyFromTokenProvider();

		// Generate token
		String token = tokenProvider.generateJwtToken(authentication, false);

		// Adjust the token to be expired by manually creating an expired token
		Date now = new Date();
		Date expiredDate = new Date(now.getTime() - 1000); // 1 second in the past
		String expiredToken = Jwts.builder()
						.setClaims(Jwts.parserBuilder()
										.setSigningKey(key)
										.build()
										.parseClaimsJws(token)
										.getBody())
						.setExpiration(expiredDate)
						.signWith(key, SignatureAlgorithm.HS512)
						.compact();

		// Test if the token is expired
		Boolean isExpired = tokenProvider.isTokenExpired(expiredToken);
		assertThat(isExpired).isTrue();
	}

	@Test
	void generateJwtToken_shouldUseRememberMeValidity_whenRememberMeIsTrue() {
		Authentication authentication = createAuthentication();
		boolean rememberMe = true;

		// Generate token
		String token = tokenProvider.generateJwtToken(authentication, rememberMe);
		Date now = new Date();
		Date expectedExpirationDate = new Date(now.getTime() + tokenProvider.getTokenValidityInMillisecondsForRememberMe());

		// Retrieve expiration date from the token
		Date actualExpirationDate = tokenProvider.getExpirationDateFromToken(token);

		// Assert
		long allowedSkew = 1000L; // Allow for a 1-second skew
		assertThat(actualExpirationDate.getTime()).isCloseTo(expectedExpirationDate.getTime(), Offset.offset(allowedSkew));
	}

	@Test
	void getAuthenticationByUsername_shouldReturnNameAndAuthorities() throws OHServiceException, OHException {
		Authentication authentication = createAuthentication();
		String username = authentication.getName();
		Collection< ? extends GrantedAuthority> authorities = authentication.getAuthorities();

		// Mock the user with same values used in the helper
		org.isf.menu.model.User user = new org.isf.menu.model.User();
		user.setUserName(username);
		user.setPasswd("password");

		// Mock permissions with same values used in the helper
		List<Permission> permissions = new ArrayList<>();
		Permission permission = new Permission();
		permission.setName("ROLE_USER");
		permissions.add(permission);

		when(userManager.getUserByName(any())).thenReturn(user);
		when(permissionManager.retrievePermissionsByUsername(any())).thenReturn(permissions);

		Authentication result = tokenProvider.getAuthenticationByUsername(username);

		assertThat(result).isNotNull();
		assertThat(result.getName()).isEqualTo(username);
		assertThat(result.getAuthorities()).isEqualTo(authorities);
	}

	@Test
	void generateRefreshToken_shouldReturnNonEmptyToken() {
		// Create a mock authentication
		Authentication authentication = createAuthentication();

		String refreshToken = tokenProvider.generateRefreshToken(authentication);

		assertThat(refreshToken).isNotNull();
		assertThat(refreshToken.length()).isGreaterThan(0);
	}

	// Helper method to generate RSA key pair
	private KeyPair generateRsaKeyPair(String algorithm) throws NoSuchAlgorithmException {
		KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance(algorithm);
		keyPairGenerator.initialize(2048);
		return keyPairGenerator.generateKeyPair();
	}

	// Helper method to create an Authentication
	private Authentication createAuthentication() {
		// Create an Authentication object with mock authorities
		List<GrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_USER"));
		Authentication authentication = new UsernamePasswordAuthenticationToken("testuser", "password", authorities);
		return authentication;
	}

	@Test
	void getAuthentication_shouldReturnNoAuthorities_whenUserHasNoPermissions() throws Exception {
		mockDatabaseAuthorities("testuser");
		String token = tokenProvider.generateJwtToken(new UsernamePasswordAuthenticationToken("testuser", "password", List.of()), false);

		Authentication result = tokenProvider.getAuthentication(token);

		assertThat(result.isAuthenticated()).isTrue();
		assertThat(result.getAuthorities()).isEmpty();
	}

	private void mockDatabaseAuthorities(String username, String... authorityNames) throws Exception {
		org.isf.menu.model.User user = new org.isf.menu.model.User();
		user.setUserName(username);
		user.setPasswd("password");
		when(userManager.getUserByName(username)).thenReturn(user);

		List<Permission> permissions = Arrays.stream(authorityNames).map(authorityName -> {
			Permission permission = new Permission();
			permission.setName(authorityName);
			return permission;
		}).toList();
		when(permissionManager.retrievePermissionsByUsername(username)).thenReturn(permissions);
	}

	// Helper method to extract key by reflection, needed to avoid getters
	private Key extractKeyFromTokenProvider() throws NoSuchFieldException, IllegalAccessException {
		Field keyField = TokenProvider.class.getDeclaredField("key");
		keyField.setAccessible(true);
		Key key = (Key) keyField.get(tokenProvider);
		return key;
	}
}
