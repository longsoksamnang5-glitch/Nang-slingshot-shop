# Requirements Checklist

“Implemented” means a source implementation exists. Rows marked “Partial / conflict” have source code but cannot be treated as meeting the requirement until the noted issue is fixed and verified.

## Modules

| Requirement | Implementation | Status |
|---|---|---|
| Authentication: register/login/logout | `RegisterController`, `AuthController`, `AccountService`, `ApiAuthController` | Implemented (session-based) |
| Dashboard | `AdminDashboardController`, `admin/dashboard.html` | Implemented |
| Category management | `AdminCategoryController`, `CategoryService`, `admin/categories/*` | Implemented |
| Product/shop management | `HomeController`, `AdminProductController`, `ProductService`, `ApiProductController` | Partial / API conflict; see Product endpoint rows |
| Customer management | `AdminCustomerController`, `CustomerService`, `admin/customers/*` | Implemented |
| Shopping cart | `CartController`, `ApiCartController`, `CartService`, `Cart`/`CartItem` | Implemented in source |
| Order management | `AdminOrderController`, `MyOrdersController`, `OrderService`, `CustomerOrderService`, `ApiOrderController` | Implemented in source |
| Payment management | `AdminPaymentController`, `PaymentService`, `ApiPaymentController` | Implemented in source |
| REST API | Controllers under `com.example.demo.api` | Partial: legacy duplicate product controller conflicts with API rules |

## Required tables

| Requirement | Entity / mapping | Status |
|---|---|---|
| `users` | `ApplicationUser` (`@Table(name="users")`); also legacy `User` maps to the same table | Partial: duplicate entity mapping/password-column mismatch |
| `categories` | `Category` | Implemented |
| `products` | `Product` | Implemented |
| `customers` | `Customer` | Implemented |
| `carts` | `Cart` | Implemented |
| `cart_items` | `CartItem`, unique `(cart_id, product_id)` | Implemented |
| `orders` | `Order` | Implemented |
| `order_items` | `OrderItem` | Implemented |
| `payments` | `Payment` | Implemented |

## REST endpoints

| Requirement endpoint | Implementation | Status |
|---|---|---|
| `POST /api/auth/register` | `api/ApiAuthController.java` | Implemented |
| `POST /api/auth/login` | `api/ApiAuthController.java` | Implemented |
| `POST /api/auth/logout` | `api/ApiAuthController.java` | Implemented |
| `GET /api/categories` | `api/ApiCategoryController.java` | Implemented |
| `GET /api/categories/{id}` | `api/ApiCategoryController.java` | Implemented |
| `POST /api/categories` | `api/ApiCategoryController.java` | Implemented |
| `PUT /api/categories/{id}` | `api/ApiCategoryController.java` | Implemented |
| `DELETE /api/categories/{id}` | `api/ApiCategoryController.java` | Implemented; used categories conflict with 409 |
| `GET /api/products` | `Controller/ProductController.java` and `api/ApiProductController.java` | Partial / conflict: duplicate mapping; legacy returns JPA entities |
| `GET /api/products/{id}` | `Controller/ProductController.java` and `api/ApiProductController.java` | Partial / conflict: duplicate mapping; legacy returns JPA entity |
| `POST /api/products` | `Controller/ProductController.java` and `api/ApiProductController.java` | Partial / conflict: legacy accepts entity input including direct stock/cost fields |
| `PUT /api/products/{id}` | `Controller/ProductController.java` and `api/ApiProductController.java` | Partial / conflict: legacy accepts entity input and bypasses intended DTO validation |
| `DELETE /api/products/{id}` | `Controller/ProductController.java` and `api/ApiProductController.java` | Partial / conflict: duplicate mapping; old behavior differs |
| `GET /api/products/search?keyword=...` | `api/ApiProductController.java` | Implemented in DTO controller; product route conflicts remain |
| `POST /api/products/{id}/image` | `api/ApiProductController.java` | Implemented in DTO controller |
| `GET /api/orders` | `api/ApiOrderController.java` | Implemented |
| `GET /api/orders/{id}` | `api/ApiOrderController.java` | Implemented; customer non-owners receive not found |
| `POST /api/orders` | `api/ApiOrderController.java`, `OrderService.createOrder` | Implemented; customer can omit items to use database cart |
| `PUT /api/orders/{id}/status` | `api/ApiOrderController.java`, `OrderService.updateStatus` / `cancelPendingOrder` | Implemented in source |

## Additional API endpoints

| Endpoint | Implementation | Status |
|---|---|---|
| `GET /api/cart` | `api/ApiCartController.java` | Implemented; customer only |
| `POST /api/cart/items` | `api/ApiCartController.java` | Implemented; customer only |
| `PUT /api/cart/items/{productId}` | `api/ApiCartController.java` | Implemented; customer only |
| `DELETE /api/cart/items/{productId}` | `api/ApiCartController.java` | Implemented; customer only |
| `GET /api/payments` | `api/ApiPaymentController.java`, `PaymentService.java` | Implemented in source; admin/staff only |

## Important verification/remediation items

1. Remove or reconcile `Controller/ProductController.java` with `api/ApiProductController.java`. Keep a single route owner that returns DTOs, validates input and does not enable wildcard CORS.
2. Consolidate `Entity/User.java` into the `ApplicationUser` model, or otherwise remove the duplicate table mapping and establish a single password column/schema.
3. Run the application with MySQL and execute the manual checklist in `test-report.md` before marking manual results as passed.
