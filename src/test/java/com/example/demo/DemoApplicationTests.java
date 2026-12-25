package com.example.demo;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Category;
import com.example.demo.Entity.Customer;
import com.example.demo.Entity.EmailAuthToken;
import com.example.demo.Entity.EmailVerificationCode;
import com.example.demo.Entity.Order;
import com.example.demo.Entity.OrderItem;
import com.example.demo.Entity.Payment;
import com.example.demo.Entity.Product;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.CategoryRepository;
import com.example.demo.Repository.CustomerRepository;
import com.example.demo.Repository.EmailAuthTokenRepository;
import com.example.demo.Repository.EmailVerificationCodeRepository;
import com.example.demo.Repository.OrderRepository;
import com.example.demo.Repository.PaymentRepository;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.dto.RankedShopProductRow;
import com.example.demo.enums.EmailAuthPurpose;
import com.example.demo.enums.OrderStatus;
import com.example.demo.enums.PaymentMethod;
import com.example.demo.enums.PaymentStatus;
import com.example.demo.enums.ProductStatus;
import com.example.demo.enums.Role;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.ShopService;
import com.example.demo.service.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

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

	@Autowired
	private CategoryRepository categoryRepository;

	@Autowired
	private CustomerRepository customerRepository;

	@Autowired
	private OrderRepository orderRepository;

	@Autowired
	private PaymentRepository paymentRepository;

	@Autowired
	private ProductRepository productRepository;

	@Autowired
	private ShopService shopService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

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

	@Test
	@Transactional
	void popularRankingCountsOnlyPaidOrDeliveredOrdersAndKeepsOutOfStockLast() {
		Category category = categoryRepository.saveAndFlush(new Category("Ranking test"));
		Customer customer = customerRepository.saveAndFlush(customer());
		Product pinned = saveShopProduct(category, "Pinned item", "RANK-PIN", 4, true);
		Product bestSeller = saveShopProduct(category, "All-time leader", "RANK-ALL", 5, false);
		Product popular = saveShopProduct(category, "Recent leader", "RANK-RECENT", 6, false);
		Product cancelled = saveShopProduct(category, "Cancelled order", "RANK-CANCEL", 5, false);
		Product refunded = saveShopProduct(category, "Refunded order", "RANK-REFUND", 5, false);
		Product outOfStock = saveShopProduct(category, "Out of stock", "RANK-OUT", 0, false);

		saveSalesOrder(customer, bestSeller, OrderStatus.PENDING, PaymentStatus.PAID, 2);
		Order oldSale = saveSalesOrder(customer, bestSeller, OrderStatus.PENDING, PaymentStatus.PAID, 40);
		jdbcTemplate.update("update orders set created_at = ? where id = ?",
				java.sql.Timestamp.valueOf(LocalDateTime.now().minusDays(60)), oldSale.getId());
		saveSalesOrder(customer, popular, OrderStatus.PENDING, PaymentStatus.PAID, 5);
		saveSalesOrder(customer, cancelled, OrderStatus.CANCELLED, PaymentStatus.PAID, 100);
		saveSalesOrder(customer, refunded, OrderStatus.DELIVERED, PaymentStatus.REFUNDED, 100);
		saveSalesOrder(customer, outOfStock, OrderStatus.PENDING, PaymentStatus.PAID, 200);

		Page<RankedShopProductRow> ranked = productRepository.searchRankedActiveProducts(
				"", 0L, LocalDateTime.now().minusDays(30), "popular", PageRequest.of(0, 20));
		Map<Long, RankedShopProductRow> byId = ranked.getContent().stream()
				.collect(Collectors.toMap(RankedShopProductRow::getId, Function.identity()));
		List<Long> orderedIds = ranked.getContent().stream().map(RankedShopProductRow::getId).toList();

		assertEquals(pinned.getId(), orderedIds.get(0));
		assertTrue(orderedIds.indexOf(popular.getId()) < orderedIds.indexOf(bestSeller.getId()));
		assertEquals(5L, byId.get(popular.getId()).getPopularUnits());
		assertEquals(42L, byId.get(bestSeller.getId()).getAllTimeUnits());
		assertEquals(2L, byId.get(bestSeller.getId()).getPopularUnits());
		assertEquals(0L, byId.get(cancelled.getId()).getAllTimeUnits());
		assertEquals(0L, byId.get(refunded.getId()).getAllTimeUnits());
		assertEquals(outOfStock.getId(), orderedIds.get(orderedIds.size() - 1));
		assertEquals(200L, byId.get(outOfStock.getId()).getPopularUnits());
	}

	@Test
	@Transactional
	void rankedSearchKeepsCategoryKeywordAndPageCount() {
		Category category = categoryRepository.saveAndFlush(new Category("Filter ranking test"));
		saveShopProduct(category, "Filter item one", "FILTER-ONE", 5, false);
		saveShopProduct(category, "Filter item two", "FILTER-TWO", 5, false);
		saveShopProduct(category, "Other item", "OTHER-ITEM", 5, false);

		Page<com.example.demo.dto.ShopProductView> result =
				shopService.search("filter", category.getId(), "popular", 0, 1);

		assertEquals(2, result.getTotalElements());
		assertEquals(2, result.getTotalPages());
		assertEquals(1, result.getContent().size());
		assertTrue(result.getContent().get(0).name().toLowerCase().contains("filter"));
	}

	private Product saveShopProduct(Category category, String name, String sku, int stock, boolean pinned) {
		Product product = new Product();
		product.setName(name);
		product.setSku(sku);
		product.setCategory(category);
		product.setSellingPrice(java.math.BigDecimal.TEN);
		product.setCostPrice(java.math.BigDecimal.ONE);
		product.setStockQuantity(stock);
		product.setStatus(ProductStatus.ACTIVE);
		product.setPinned(pinned);
		return productRepository.saveAndFlush(product);
	}

	private Order saveSalesOrder(Customer customer, Product product, OrderStatus status,
								 PaymentStatus paymentStatus, int quantity) {
		Order order = new Order();
		order.setOrderNumber("RANK-" + java.util.UUID.randomUUID()
				.toString().replace("-", "").substring(0, 12));
		order.setCustomer(customer);
		order.setStatus(status);
		OrderItem item = new OrderItem();
		item.setProduct(product);
		item.setProductName(product.getName());
		item.setUnitPrice(product.getSellingPrice());
		item.setUnitCost(product.getCostPrice());
		item.setQuantity(quantity);
		item.calculateLineTotal();
		order.addItem(item);
		order.recalculateTotals();
		order = orderRepository.saveAndFlush(order);

		Payment payment = new Payment();
		payment.setOrder(order);
		payment.setAmount(order.getTotalAmount());
		payment.setMethod(PaymentMethod.CASH_ON_DELIVERY);
		payment.setStatus(paymentStatus);
		paymentRepository.saveAndFlush(payment);
		return order;
	}

	private static Customer customer() {
		Customer customer = new Customer();
		customer.setFullName("Ranking test customer");
		customer.setPhone("012345678");
		return customer;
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
