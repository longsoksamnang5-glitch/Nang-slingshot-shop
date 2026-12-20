# NANG Slingshot Shop

School final project: an e-commerce application with a Spring MVC/Thymeleaf web shop and a REST API.

> **Implementation note:** This README records the current source, including known gaps. In particular, two controllers currently map `/api/products`, and one returns JPA entities directly. See [Known implementation gaps](#known-implementation-gaps) and the requirements checklist before demonstrating the product API.

## Features

| Module | Current functionality |
|---|---|
| Authentication | Session-based login/logout, customer registration, optional Google sign-in, role-based access (`ADMIN`, `STAFF`, `CUSTOMER`), customer profile and password changes |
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
- MySQL with XAMPP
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
| `/register`, `/login` | Customer registration and login | Public |
| `/google-signup` | Complete a new Google account with a phone number | Public; session-bound OAuth flow |
| `/verify-email` | Registration/login/email-change verification code | Public; session-bound flow |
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
| POST | `/api/auth/register` | Public | `{"fullName":"Sam User","username":"sam1","email":"sam@example.com","phone":"012345678","address":"Phnom Penh","password":"Password1","confirmPassword":"Password1"}` | `201` with account JSON; account stays unverified |
| POST | `/api/auth/verify-email` | Public | `{"email":"sam@example.com","code":"123456"}` | `204`; verifies the account |
| POST | `/api/auth/resend-verification` | Public | `{"email":"sam@example.com"}` | `204`; sends another code after the resend cooldown |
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

## Email sign-in and verification

The web login accepts either a username or a verified email address. New customer registration requires an email and verifies it with a 6-digit code before the account can sign in. Every web sign-in sends a 6-digit code. Codes are stored as BCrypt hashes, expire after 5 minutes, are single-use, and allow at most five guesses. Resends are throttled to one per minute.

Existing accounts are treated as verified when the new nullable `email_verified` column is first added, preserving their access. New registrations are stored as unverified until the code is confirmed. Hibernate `ddl-auto=update` adds that column and the `email_auth_tokens` table without dropping existing tables or records.

### Google sign-in

Google sign-in is optional and appears on the login page only after OAuth credentials are configured. Create an OAuth client in Google Cloud Console, set its authorized redirect URI to `http://localhost:8080/login/oauth2/code/google`, then configure these environment variables before starting the application:

```powershell
$env:GOOGLE_OAUTH_ENABLED="true"
$env:GOOGLE_CLIENT_ID="your-google-oauth-client-id"
$env:GOOGLE_CLIENT_SECRET="your-google-oauth-client-secret"
```

Google must return a verified email address. Existing accounts are matched by email; a first-time Google user is asked for a phone number, then receives the normal email sign-in code before being signed in. The app creates a `CUSTOMER` account for first-time users and never grants administrative roles through Google registration. For a deployed site, use its HTTPS callback URL instead of the localhost URL.

Configure Gmail with environment variables before starting the application:

```powershell
$env:GMAIL_USERNAME="your-address@gmail.com"
$env:GMAIL_APP_PASSWORD="your-gmail-app-password"
$env:GMAIL_FROM="your-address@gmail.com"
$env:REMEMBER_ME_KEY="a-long-random-secret-at-least-32-characters"
$env:SESSION_COOKIE_SECURE="true"
```

Provide account email values for the seeded Admin, Staff, and Demo Customer accounts that need to sign in:

```powershell
$env:GMAIL_ADMIN_EMAIL="admin@example.com"
$env:GMAIL_STAFF_EMAIL="staff@example.com"
$env:GMAIL_CUSTOMER_EMAIL="customer@example.com"
```

Use a Gmail App Password, not the normal Gmail password. Verification and password-reset codes expire after 5 minutes and allow resend after 60 seconds. Set `SESSION_COOKIE_SECURE=true` when serving the application over HTTPS. Configure `REMEMBER_ME_KEY` to retain remember-me cookies across restarts; if it is omitted, a random signing key is generated at startup.

## Tests

Run all tests with MySQL available and configured:

```powershell
.\mvnw.cmd test
```

Run a focused test class:

```powershell
.\mvnw.cmd "-Dtest=CustomerServiceTest" test
```

Tests are under `src/test/java`. Existing unit tests cover account, cart, customer, product, inventory, order-adjacent web flows, security and other services. Full test startup uses the configured datasource, so start XAMPP MySQL before running the suite.

## Known implementation gaps

1. `Controller/ProductController.java` and `api/ApiProductController.java` both map `/api/products`; the legacy class serializes JPA entities directly and enables wildcard CORS. This conflicts with the DTO-only/no-CORS API requirements and can cause ambiguous handler mappings at startup.
2. `Entity/User.java` and `Entity/ApplicationUser.java` both map to `users` but define different password properties (`password` versus `passwordHash`). The user model should be consolidated before relying on the final users-table schema.
3. Manual browser/Postman verification has not been performed for this documentation change. See `docs/test-report.md`; unverified items are marked **NOT RUN**, not passed.
