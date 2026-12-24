package com.example.demo;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.EmailAuthToken;
import com.example.demo.Entity.EmailVerificationCode;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.EmailAuthTokenRepository;
import com.example.demo.Repository.EmailVerificationCodeRepository;
import com.example.demo.enums.EmailAuthPurpose;
import com.example.demo.enums.Role;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.MariaDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
class DemoApplicationTests {

	@Container
	static final MariaDBContainer<?> mariaDb = new MariaDBContainer<>("mariadb:11.4");

	@Autowired
	private ApplicationUserRepository userRepository;

	@Autowired
	private EmailVerificationCodeRepository verificationCodeRepository;

	@Autowired
	private EmailAuthTokenRepository authTokenRepository;

	@Autowired
	private UserService userService;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private MockMvc mockMvc;

	@DynamicPropertySource
	static void configureMariaDb(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", mariaDb::getJdbcUrl);
		registry.add("spring.datasource.username", mariaDb::getUsername);
		registry.add("spring.datasource.password", mariaDb::getPassword);
		registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
	}

	@Test
	void contextLoads() {
	}

	@Test
	@Transactional
	void canDisableAndEnableAUserWithMariaDbLocks() {
		ApplicationUser admin = saveUser("lock-admin", Role.ADMIN, true);
		ApplicationUser staff = saveUser("lock-staff", Role.STAFF, true);

		userService.setEnabled(staff.getId(), false, admin.getUsername());
		assertFalse(userRepository.findById(staff.getId()).orElseThrow().isEnabled());

		userService.setEnabled(staff.getId(), true, admin.getUsername());
		assertTrue(userRepository.findById(staff.getId()).orElseThrow().isEnabled());
	}

	@Test
	@Transactional
	void cannotDisableTheLastActiveAdministratorInMariaDb() {
		ApplicationUser admin = saveUser("only-lock-admin", Role.ADMIN, true);

		assertThrows(BusinessException.class,
				() -> userService.setEnabled(admin.getId(), false, "another-admin"));
		assertTrue(userRepository.findById(admin.getId()).orElseThrow().isEnabled());
	}

	@Test
	@Transactional
	void otherPessimisticRepositoryLocksExecuteOnMariaDb() {
		ApplicationUser user = saveUser("lock-token-user", Role.STAFF, true);

		EmailVerificationCode verificationCode = new EmailVerificationCode();
		verificationCode.setEmail("lock-code@example.com");
		verificationCode.setCodeHash("hash");
		verificationCode.setExpiresAt(Instant.now().plusSeconds(60));
		verificationCodeRepository.saveAndFlush(verificationCode);

		EmailAuthToken authToken = new EmailAuthToken();
		authToken.setUser(user);
		authToken.setPurpose(EmailAuthPurpose.LOGIN);
		authToken.setTokenHash("hash");
		authToken.setExpiresAt(Instant.now().plusSeconds(60));
		authTokenRepository.saveAndFlush(authToken);

		assertTrue(verificationCodeRepository.lockByEmail("lock-code@example.com").isPresent());
		assertTrue(authTokenRepository
				.lockByUserIdAndPurpose(user.getId(), EmailAuthPurpose.LOGIN).isPresent());
	}

	@Test
	@Transactional
	void registrationCanBeFollowedByPasswordLoginWithoutEmailVerification() throws Exception {
		MockHttpSession session = registerCustomer("unverified-login", "unverified@example.com");
		ApplicationUser user = userRepository.findByUsernameIgnoreCase("unverified-login").orElseThrow();
		assertFalse(user.isEmailVerified());

		CsrfState csrf = csrfState("/login", session);
		MvcResult login = mockMvc.perform(post("/login")
						.session(csrf.session())
						.param(csrf.parameterName(), csrf.token())
						.param("username", "unverified-login")
						.param("password", "Password123"))
				.andExpect(redirectedUrl("/"))
				.andReturn();

		assertNotNull(login.getRequest().getSession(false)
				.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY));
		assertFalse(userRepository.findById(user.getId()).orElseThrow().isEmailVerified());
	}

	@Test
	@Transactional
	void wrongPasswordAndDuplicateUsernameOrEmailAreRejected() throws Exception {
		MockHttpSession session = registerCustomer("duplicate-user", "duplicate@example.com");

		CsrfState loginCsrf = csrfState("/login", session);
		mockMvc.perform(post("/login")
						.session(loginCsrf.session())
						.param(loginCsrf.parameterName(), loginCsrf.token())
						.param("username", "duplicate-user")
						.param("password", "WrongPassword123"))
				.andExpect(redirectedUrl("/login?error"));

		CsrfState registerCsrf = csrfState("/register", session);
		mockMvc.perform(registerPost(registerCsrf, "duplicate-user", "another@example.com"))
				.andExpect(status().isOk())
				.andExpect(view().name("shop/register"));

		registerCsrf = csrfState("/register", session);
		mockMvc.perform(registerPost(registerCsrf, "another-user", "duplicate@example.com"))
				.andExpect(status().isOk())
				.andExpect(view().name("shop/register"));
	}

	@Test
	@Transactional
	void rememberMeCookieIsIssuedAndPostLogoutClearsIt() throws Exception {
		MockHttpSession session = registerCustomer("remember-user", "remember@example.com");
		CsrfState loginCsrf = csrfState("/login", session);
		MvcResult login = mockMvc.perform(post("/login")
						.session(loginCsrf.session())
						.param(loginCsrf.parameterName(), loginCsrf.token())
						.param("username", "remember-user")
						.param("password", "Password123")
						.param("remember-me", "true"))
				.andExpect(redirectedUrl("/"))
				.andReturn();

		assertNotNull(login.getResponse().getCookie("remember-me"));
		MockHttpSession authenticatedSession =
				(MockHttpSession) login.getRequest().getSession(false);
		CsrfState logoutCsrf = csrfState("/login", authenticatedSession);
		MvcResult logout = mockMvc.perform(post("/logout")
						.session(logoutCsrf.session())
						.param(logoutCsrf.parameterName(), logoutCsrf.token()))
				.andExpect(redirectedUrl("/login?logout"))
				.andReturn();

		assertNotNull(logout.getResponse().getCookie("remember-me"));
		assertEquals(0, logout.getResponse().getCookie("remember-me").getMaxAge());
	}

	@Test
	@Transactional
	void adminCanStillLogInWithUsernameAndPassword() throws Exception {
		ApplicationUser admin = saveUser("auth-admin", Role.ADMIN, true);
		admin.setPasswordHash(passwordEncoder.encode("Password123"));
		userRepository.saveAndFlush(admin);

		CsrfState csrf = csrfState("/login", null);
		mockMvc.perform(post("/login")
						.session(csrf.session())
						.param(csrf.parameterName(), csrf.token())
						.param("username", "auth-admin")
						.param("password", "Password123"))
				.andExpect(redirectedUrl("/admin/dashboard"));
	}

	@Test
	@Transactional
	void apiRegistrationAndLoginWorkWithoutEmailVerification() throws Exception {
		String registration = """
				{"fullName":"API User","username":"api-unverified","email":"api-unverified@example.com",
				 "phone":"012345678","password":"Password123","confirmPassword":"Password123"}
				""";
		mockMvc.perform(post("/api/auth/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content(registration))
				.andExpect(status().isCreated());
		assertFalse(userRepository.findByUsernameIgnoreCase("api-unverified")
				.orElseThrow().isEmailVerified());

		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"username":"api-unverified","password":"Password123"}
								"""))
				.andExpect(status().isOk());
	}

	private ApplicationUser saveUser(String username, Role role, boolean enabled) {
		ApplicationUser user = new ApplicationUser();
		user.setUsername(username);
		user.setPasswordHash("test-password-hash");
		user.setFullName(username);
		user.setRole(role);
		user.setEnabled(enabled);
		return userRepository.saveAndFlush(user);
	}

	private MockHttpSession registerCustomer(String username, String email) throws Exception {
		CsrfState csrf = csrfState("/register", null);
		mockMvc.perform(registerPost(csrf, username, email))
				.andExpect(redirectedUrl("/login?registered"));
		return csrf.session();
	}

	private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder registerPost(
			CsrfState csrf, String username, String email) {
		return post("/register")
				.session(csrf.session())
				.param(csrf.parameterName(), csrf.token())
				.param("fullName", "Test Customer")
				.param("username", username)
				.param("email", email)
				.param("phone", "012345678")
				.param("address", "Test address")
				.param("password", "Password123")
				.param("confirmPassword", "Password123");
	}

	private CsrfState csrfState(String path, MockHttpSession session) throws Exception {
		var request = get(path);
		if (session != null) {
			request.session(session);
		}
		MvcResult result = mockMvc.perform(request).andReturn();
		CsrfToken token = (CsrfToken) result.getRequest().getAttribute(CsrfToken.class.getName());
		if (token == null) {
			token = (CsrfToken) result.getRequest().getAttribute("_csrf");
		}
		assertNotNull(token, "The form page should provide a CSRF token");
		return new CsrfState((MockHttpSession) result.getRequest().getSession(false),
				token.getParameterName(), token.getToken());
	}

	private record CsrfState(MockHttpSession session, String parameterName, String token) {
	}
}
