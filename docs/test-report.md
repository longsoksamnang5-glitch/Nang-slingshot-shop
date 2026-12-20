# Manual Test Checklist

This is the manual verification checklist for a teacher/demo run. The **Result** column is deliberately marked **NOT RUN** until a person executes the steps against the running application; automated unit tests are not evidence of a manual browser/Postman pass.

| Feature | Steps | Expected result | Result |
|---|---|---|---|
| Database startup | Start XAMPP MySQL; create `demo_db`; run `.\mvnw.cmd spring-boot:run`; open `/setup-check` | Application starts and returns category/product counts | NOT RUN |
| Seeded login | Sign in as `admin`, `staff`, and `customer1` using README credentials | Admin/staff reach dashboard; customer is authenticated as customer | NOT RUN |
| Customer registration | Open `/register`, submit valid and invalid data | Valid account created; invalid values show validation messages | NOT RUN |
| Public shop | Open `/`, `/products`, and a product detail page | Public active products show; inactive/out-of-stock behavior matches shop rules | NOT RUN |
| Category management | As staff, create/edit a category; attempt deletion with products assigned | Category changes save; used category is not deleted and shows a clear message | NOT RUN |
| Inventory | Use Stock In and Stock Out; view inventory history/alerts | Stock changes are recorded with history; invalid stock change is rejected | NOT RUN |
| Product stock protection | Create a product and inspect quantity; add stock from inventory | New product starts at zero; quantity changes through inventory, not product form | NOT RUN |
| Visitor cart | Without login, add items, change quantity and remove an item | Session cart updates; requested quantity never exceeds available stock | NOT RUN |
| Customer cart persistence | Sign in as customer, add an item, navigate away and return | Customer cart is retrieved from the database | NOT RUN |
| Login cart merge | Add visitor-cart items, then log in as a customer with an existing cart | Quantities merge, are limited by current stock, and unavailable items produce notices | NOT RUN |
| Checkout | As customer, checkout with an available item | Pending order is created using database prices/shipping; cart is cleared | NOT RUN |
| Order status/stock | As staff, confirm an order; attempt a second confirmation; cancel when allowed | Stock is deducted once and restored once on cancellation | NOT RUN |
| Customer ownership | As one customer, open another customer's order URL | The other customer's order is not disclosed | NOT RUN |
| Customer management | As staff, add a customer; inspect a customer with orders/account and one without | Blocked customer has a clear explanation and no delete button; eligible deletion is audited | NOT RUN |
| Payment list | Open `/admin/payments`; search and filter status/method; change pages | Matching rows and paid/unpaid/refunded totals display | NOT RUN |
| Mark paid/refund | Mark an unpaid payment paid; cancel an applicable paid order | Payment changes to Paid; cancellation shows Refunded where business rules apply | NOT RUN |
| API auth | In Postman register/login/logout and retain the session cookie | JSON user response and session behavior; logout returns 204 | NOT RUN |
| API categories | In Postman list/get categories; create/update/delete as staff | Correct JSON/status codes; deleting a used category returns 409 | NOT RUN |
| API products | In Postman list/get/search and write/upload as staff | DTO fields only, active public listing, stock not directly editable | NOT RUN — legacy duplicate controller must be resolved first |
| API cart/orders | In Postman as customer, use cart and create/read/cancel own order | Customer ownership is enforced; order uses database prices and stock checks | NOT RUN |
| API payments | In Postman call `GET /api/payments` as staff, then as customer | Staff receives filtered/paged payment JSON; customer receives 403 | NOT RUN |

## Automated evidence currently recorded

- `CustomerServiceTest` passed after customer add/delete rules were added.
- Focused `CartServiceTest`, `SecurityConfigTest`, and `ApiOrderAccessServiceTest` have passed in prior implementation checks.
- A complete manual browser/Postman run has not been performed for this report.
