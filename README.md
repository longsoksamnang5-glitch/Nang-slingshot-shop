# NANG Slingshot Shop

School final project: an e-commerce application with a Spring MVC/Thymeleaf web shop and a REST API.

> **Implementation note:** This README records the current source, including known gaps. In particular, two controllers currently map `/api/products`, and one returns JPA entities directly. See [Known implementation gaps](#known-implementation-gaps) and the requirements checklist before demonstrating the product API.

## Features

| Module | Current functionality |
|---|---|
| Authentication | Username/password login, direct customer registration, optional Google sign-in, role-based access (`ADMIN`, `STAFF`, `CUSTOMER`), customer profile and password changes |
| Dashboard | Admin/staff dashboard and summary figures |
| Category | Category list/create/edit/delete; deletion is blocked while products reference a category |
| Product | Public active-product shop, search/details, admin product management, image uploads |
| Customer | Admin/staff customer list, add/edit/detail/delete; deletion blocked for customers with orders or an online account |
| Shopping cart | Visitor session cart; logged-in customer database cart; merge on login; stock-limited quantities |
| Order | Checkout and order history; Pending orders; stock is deducted on confirmation and restored on permitted cancellation |
| Payment | Admin payment list, filters, totals, mark-as-paid and refunded status display |
| REST API | Session-cookie API endpoints for authentication, categories, products, cart, orders and payments (see API caveats below) |
| Inventory | Stock in/out/adjustment, transaction history and stock alerts |
| Other administration | Suppliers, expenses, sales reports, users/roles, settings, invoices and packing slips |

No auction/bidding/winner module is present.

## Technology

- Java 21
- Spring Boot 4.1.2
- Maven Wrapper
- Spring MVC, Thymeleaf, Spring Data JPA, Spring Security
- MariaDB/MySQL (local XAMPP or Railway)
- Bootstrap 5
- JUnit 5 and Mockito

## Run locally

1. Install Java 21 and start **MySQL** in the XAMPP Control Panel.
2. In phpMyAdmin or the MySQL console, create the development database:

   ```sql
   CREATE DATABASE demo_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   ```

3. Check `src/main/resources/application.properties`. The default connection is `root` with an empty password at `localhost:3306`.
4. From the project root, run:

   ```powershell
   .\mvnw.cmd spring-boot:run
   ```

5. Open [http://localhost:8080](http://localhost:8080). Hibernate uses `ddl-auto=update`; the application creates/updates tables and seeds default accounts.

If MySQL is not running or credentials differ from the properties, startup and database-backed tests will fail.

### Default accounts

| Role | Username | Password |
|---|---|---|
| Admin | `admin` | `Admin@123` |
| Staff | `staff` | `Staff@123` |
| Customer | `customer1` | `Customer@123` |

These are configured in `src/main/resources/application.properties` and seeded on startup. Change them before any non-development use.

## Web pages

| URL | Purpose | Access |
|---|---|---|
| `/`, `/home` | Shop home | Public |
| `/products` | Product catalogue and search | Public |
| `/products/{id}` | Product details | Public; active products only |
| `/contact`, `/about` | Shop information | Public |
| `/register`, `/login` | Customer registration and username/password login | Public |
| `/google-signup` | Complete a new Google account with a phone number | Public; session-bound OAuth flow |
| `/forgot-password`, `/reset-password` | Request and apply password-reset code | Public |
| `/cart` | Web shopping cart | Public visitor cart or logged-in customer cart |
| `/checkout` | Place an order | Customer |
| `/account` | Customer profile/password | Customer |
| `/my-orders` | Customer order list | Customer |
| `/my-orders/{orderNumber}` | Customer order details | Owner only |
| `/my-orders/{orderNumber}/invoice` | Customer invoice | Owner only |
| `/admin/dashboard` | Dashboard | Admin, Staff |
| `/admin/categories` | Category management | Admin, Staff |
| `/admin/products` | Product management | Admin, Staff |
| `/admin/inventory` | Inventory overview and alerts | Admin, Staff |
| `/admin/stock-in`, `/admin/stock-out` | Record stock movement | Admin, Staff |
| `/admin/orders` | Order management | Admin, Staff |
| `/admin/payments` | Payment search, totals and payment action | Admin, Staff |
| `/admin/customers` | Customer management | Admin, Staff |
| `/admin/suppliers` | Supplier management | Admin, Staff |
| `/admin/reports` | Sales reports | Admin, Staff |
| `/admin/expenses` | Expense management | Admin, Staff |
| `/admin/users` | User and role management | Admin |
| `/admin/settings` | Shop settings | Admin |
| `/setup-check` | Database connectivity/count check | Not access-restricted in current source; development check |

Web actions use their corresponding page paths; most changes are submitted with `POST`.

## REST API

Base URL: `http://localhost:8080`. API login uses the HTTP session cookie; keep the cookie jar enabled in Postman. JSON writes use `Content-Type: application/json`, except image upload which uses `multipart/form-data`.

### Authentication

| Method | URL | Caller | Example request | Example success response |
|---|---|---|---|---|
| POST | `/api/auth/register` | Public | `{"fullName":"Sam User","username":"sam1","email":"sam@example.com","phone":"012345678","address":"Phnom Penh","password":"Password1","confirmPassword":"Password1"}` | `201` with account JSON; email remains unverified and login is allowed |
| POST | `/api/auth/login` | Public | `{"username":"customer1","password":"Customer@123"}` | `200 {"id":3,"username":"customer1","fullName":"Demo Customer","role":"CUSTOMER"}`; session cookie set |
| POST | `/api/auth/logout` | Public/session cookie | No body | `204` |

### Categories

| Method | URL | Caller | Example request | Example response |
|---|---|---|---|---|
| GET | `/api/categories` | Public | — | `200 [{"id":1,"name":"Accessories","description":"Shop items"}]` |
| GET | `/api/categories/{id}` | Public | — | `200 {"id":1,"name":"Accessories","description":"Shop items"}` |
| POST | `/api/categories` | Admin, Staff | `{"name":"Accessories","description":"Shop items"}` | `201` with `Location: /api/categories/1` and category JSON |
| PUT | `/api/categories/{id}` | Admin, Staff | `{"name":"Accessories","description":"Updated"}` | `200` with category JSON |
| DELETE | `/api/categories/{id}` | Admin, Staff | — | `204`; `409` if products still use it |

### Products

Product DTO shape intended by the DTO controller:

```json
{
  "id": 7,
  "name": "Slingshot",
  "description": "Product description",
  "price": 25.00,
  "quantity": 0,
  "image": "/uploads/products/example.jpg",
  "categoryId": 1,
  "categoryName": "Accessories",
  "status": true
}
```

`status` is `true` for ACTIVE. The DTO create/update request uses `name`, `sku`, `description`, `price`, `costPrice`, `categoryId`, `minStockAlert`, and `status`. It does not accept a stock quantity; new products start at zero and inventory routes manage stock.

| Method | URL | Caller | Example request | Example response |
|---|---|---|---|---|
| GET | `/api/products?page=0&size=20` | Public | — | `200` paged active-product JSON |
| GET | `/api/products/{id}` | Public for active products; Admin/Staff can see inactive | — | `200` product DTO; `404` if unavailable |
| GET | `/api/products/search?keyword=phone&page=0&size=20` | Public | — | `200` paged product DTOs |
| POST | `/api/products` | Admin, Staff | `{"name":"Slingshot","sku":"SLING-01","description":"Product","price":25.00,"costPrice":12.00,"categoryId":1,"minStockAlert":5,"status":true}` | `201`, `Location: /api/products/7`, product DTO |
| PUT | `/api/products/{id}` | Admin, Staff | Same fields as create | `200` product DTO |
| DELETE | `/api/products/{id}` | Admin, Staff | — | `204` |
| POST | `/api/products/{id}/image` | Admin, Staff | Multipart field `file` with an image | `200` product DTO |

> **Important:** These routes currently have a legacy duplicate mapping in `Controller/ProductController.java`. That controller returns JPA `Product` entities and has `@CrossOrigin(origins = "*")`. The duplicate mapping may prevent application startup and bypasses the intended DTO-only/no-CORS API rules. Treat product API calls as **not verified** until the legacy controller is removed or reconciled.

### Cart

| Method | URL | Caller | Example request | Example response |
|---|---|---|---|---|
| GET | `/api/cart` | Customer | — | `200 {"lines":[],"itemCount":0,"subtotal":0,"shippingFee":0,"total":0,"freeShippingRemaining":null,"notices":[]}` |
| POST | `/api/cart/items` | Customer | `{"productId":7,"quantity":1}` | `200` cart JSON |
| PUT | `/api/cart/items/{productId}` | Customer | `{"productId":7,"quantity":2}` | `200` cart JSON |
| DELETE | `/api/cart/items/{productId}` | Customer | — | `204` |

### Orders

| Method | URL | Caller | Example request | Example response |
|---|---|---|---|---|
| GET | `/api/orders?page=0&size=20&status=PENDING` | Customer (own orders); Admin/Staff (all) | — | `200` paged order summaries |
| GET | `/api/orders/{id}` | Customer (own order); Admin/Staff (any order) | — | `200` order with customer, items, totals, status, payment and creation time; non-owner receives `404` |
| POST | `/api/orders` | Customer; Admin/Staff | `{"items":[{"productId":7,"quantity":1}],"paymentMethod":"CASH_ON_DELIVERY","shippingAddress":"Phnom Penh","contactPhone":"012345678","note":"Please call"}` | `201`, `Location: /api/orders/31`, order detail |
| PUT | `/api/orders/{id}/status` | Admin/Staff; owner customer may request `CANCELLED` only | `{"status":"CONFIRMED"}` | `200` updated order detail; illegal status change `409` |

Customers may omit `items` to order from their database cart; successful checkout clears that cart. Staff-created orders must include `customerId` and explicit items. Product prices and stock validation come from the database and `OrderService`.

### Payments

| Method | URL | Caller | Example request | Example response |
|---|---|---|---|---|
| GET | `/api/payments?page=0&size=20&status=UNPAID&method=CASH_ON_DELIVERY&keyword=ORD` | Admin, Staff | — | `200` paged payment rows plus paid/unpaid/refunded totals |

### API errors and known caveats

The API error handler returns JSON shaped like:

```json
{"timestamp":"2026-12-08T03:00:00Z","status":400,"error":"Validation failed","message":"Validation failed","errors":[{"field":"name","message":"Category name is required"}]}
```

The intended security configuration keeps CSRF for web forms and ignores it for `/api/**` to support session-cookie clients. The product legacy controller's CORS annotation is a deviation from the no-CORS requirement.

## Postman

Import:

- Collection: `docs/postman/ecommerce.postman_collection.json`
- Environment: `docs/postman/ecommerce.postman_environment.json`

Select **NANG Slingshot Local**, set `baseUrl` if needed, and keep Postman's cookie jar enabled. Run requests in order; IDs are saved into collection variables. The supplied collection includes requests and status assertions, but its sample flow may need a real category and stocked product first. Product inventory is managed via the web inventory screens.

## Registration, sign-in and password recovery

Registration and login use the existing username/password flow without an email-verification step. New password accounts keep `emailVerified=false`; this flag does not prevent sign-in. Failed login attempts are limited to five per 15 minutes for each IP/username pair, and registration requests are limited to 10 per IP per minute in each application instance.

Forgot-password recovery still sends a six-digit code by email. Codes are stored as BCrypt hashes, expire after 5 minutes, are single-use, allow at most five guesses, and can be requested once per 60 seconds per account. Password reset works for accounts whose email is not verified and does not change their `emailVerified` flag.

Password-reset email uses Brevo SMTP. Set `BREVO_SMTP_LOGIN`, `BREVO_SMTP_KEY`, and `MAIL_FROM` in the environment. The application connects to `smtp-relay.brevo.com` on port 587 with authentication and STARTTLS. If port 587 is blocked, set `SPRING_MAIL_PORT=2525`. Do not commit these values.

### Google sign-in

Google sign-in is optional and appears when `GOOGLE_OAUTH_ENABLED=true` and both OAuth credentials are configured. In Google Cloud Console:

1. Select or create a Google Cloud project and configure its OAuth consent screen. Add test users if the app remains in Testing.
2. Create an OAuth client ID with application type **Web application**.
3. Add authorized redirect URIs for local development and the deployed Railway domain:
   - `http://localhost:8080/login/oauth2/code/google`
   - `https://<your-railway-domain>/login/oauth2/code/google`
4. Configure the client ID and secret as environment variables (never commit them):

```powershell
$env:GOOGLE_OAUTH_ENABLED="true"
$env:GOOGLE_CLIENT_ID="your-google-oauth-client-id"
$env:GOOGLE_CLIENT_SECRET="your-google-oauth-client-secret"
$env:BREVO_SMTP_LOGIN="your-brevo-smtp-login"
$env:BREVO_SMTP_KEY="your-brevo-smtp-key"
$env:MAIL_FROM="verified-sender@example.com"
```

Google must return a verified email address. An existing password account whose email is not verified cannot be linked automatically; sign in with its username and password instead. A first-time Google user is asked for a phone number and is signed in after account creation. The app creates a `CUSTOMER` account for first-time users and never grants administrative roles through Google registration.

### Railway environment

In the Railway app service's **Variables** settings, add:

- `BREVO_SMTP_LOGIN`: the SMTP login provided by Brevo.
- `BREVO_SMTP_KEY`: the SMTP key provided by Brevo.
- `MAIL_FROM`: the verified sender address used for outgoing email.
- `SPRING_MAIL_PORT`: optional SMTP port override (`587` by default; use `2525` if port 587 is blocked).
- `ADMIN_PASSWORD`, `STAFF_PASSWORD`, and `CUSTOMER_PASSWORD`: optional passwords for first-run bootstrap accounts. Accounts are not created if the corresponding variable is unset.
- `GOOGLE_OAUTH_ENABLED`: `true` to show and enable Google sign-in.
- `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`: the Web application OAuth credentials.
- `SESSION_COOKIE_SECURE`: `true` when the site is served over HTTPS.
- `REMEMBER_ME_KEY`: an optional long random value to retain remember-me cookies across restarts.
- `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD`: the MariaDB connection values. The JDBC URL must begin with `jdbc:mariadb://`.

Railway supplies `PORT`; the application uses it automatically. After the Railway public domain is active, add its exact HTTPS callback URI to the Google OAuth client's authorized redirect URIs. Set the Google consent screen to an appropriate publishing state and add any required test users. Configure account email values for seeded Admin/Staff/Customer accounts if those accounts need code sign-in; use Gmail addresses. Never put app passwords or OAuth secrets in source control.

## Tests

Run the test suite with Docker available. The MariaDB integration tests use a disposable Testcontainers database; they are skipped when Docker is unavailable:

```powershell
.\mvnw.cmd test
```

Run a focused test class:

```powershell
.\mvnw.cmd "-Dtest=CustomerServiceTest" test
```

Tests are under `src/test/java`. Unit tests cover account, cart, customer, product, inventory, order-adjacent web flows, security and other services. The MariaDB integration tests verify the real database locking behavior and do not use the configured application datasource.

## Known implementation gaps

1. `Controller/ProductController.java` and `api/ApiProductController.java` both map `/api/products`; the legacy class serializes JPA entities directly and enables wildcard CORS. This conflicts with the DTO-only/no-CORS API requirements and can cause ambiguous handler mappings at startup.
2. `Entity/User.java` and `Entity/ApplicationUser.java` both map to `users` but define different password properties (`password` versus `passwordHash`). The user model should be consolidated before relying on the final users-table schema.
3. Manual browser/Postman verification has not been performed for this documentation change. See `docs/test-report.md`; unverified items are marked **NOT RUN**, not passed.
