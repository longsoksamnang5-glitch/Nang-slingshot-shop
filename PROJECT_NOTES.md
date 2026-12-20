# NANG Slingshot Shop - Project Notes

## Steps finished
- Spring Boot 4.1.x Maven project configured for Java 21, MySQL, MVC, Thymeleaf, JPA, Security, validation, and tests.
- Core entities, repositories, services, DTOs, controllers, security configuration, seeders, templates, and static assets exist.
- Cart, checkout, order, stock, admin dashboard, reports, users, customers, suppliers, expenses, inventory, settings, and registration features have source files.
- Stock transactions and order stock-deduction/restoration logic are implemented.

## Existing files (paths only)
- pom.xml
- mvnw
- mvnw.cmd
- src/main/resources/application.properties
- src/main/java/com/example/demo/DemoApplication.java
- src/main/java/com/example/demo/Entity/*.java
- src/main/java/com/example/demo/Repository/*.java
- src/main/java/com/example/demo/Controller/*.java
- src/main/java/com/example/demo/service/*.java
- src/main/java/com/example/demo/dto/*.java
- src/main/java/com/example/demo/enums/*.java
- src/main/java/com/example/demo/config/*.java
- src/main/java/com/example/demo/exception/*.java
- src/main/resources/templates/*.html
- src/main/resources/templates/admin/**/*.html
- src/main/resources/templates/fragments/*.html
- src/main/resources/templates/print/*.html
- src/main/resources/templates/shop/*.html
- src/main/resources/static/css/*.css
- src/main/resources/static/js/*.js
- src/main/resources/static/uploads/
- src/test/java/com/example/demo/**/*.java

## Entities
- AppSetting: key, value, updatedAt
- ApplicationUser: id, username, passwordHash, fullName, role, enabled, customer, createdAt
- AuditLog: id, username, action, entityName, entityId, details, createdAt
- Category: id, name, description
- Customer: id, fullName, email, phone, address, createdAt
- Expense: id, title, category, amount, expenseDate, note, createdBy, createdAt
- Order: id, orderNumber, customer, items, subtotal, shippingFee, totalAmount, paymentMethod, status, stockDeducted, shippingAddress, contactPhone, note, createdAt, updatedAt, version
- OrderItem: id, order, product, productName, unitPrice, unitCost, quantity, lineTotal
- Payment: id, order, amount, method, status, reference, paidAt, createdAt
- Product: id, name, sku, category, description, sellingPrice, costPrice, stockQuantity, minStockAlert, status, images, createdAt, version
- ProductImage: id, product, imageUrl, mainImage
- StockTransaction: id, product, type, quantity, previousQuantity, newQuantity, unitCost, supplier, order, reason, movementDate, performedBy, createdAt
- Supplier: id, name, phone, email, address
- User: id, username, password

## Business rules
- Prices and totals use BigDecimal; order item price and stock are server-controlled.
- Cart quantities cannot exceed 100 per product or current available stock.
- Cart refresh removes unavailable/sold-out items and reduces excessive quantities.
- Free shipping applies only when configured subtotal reaches the free-shipping threshold.
- Stock changes are transactional and use product-row locking.
- Stock is deducted exactly once when order stock is marked deducted and restored exactly once when applicable.
- Order cancellation/restoration and stock changes must be atomic.
- Manual stock reductions require explicit STOCK_OUT, DAMAGED, or LOST reasons.
- Stock-in can update cost using the weighted-average cost when requested.

## Known problems
- Java package folders Entity, Repository, and Controller use capital letters, not the required lowercase entity, repository, and controller names.
- Several test classes are inside src/main/java/com/example/demo/service instead of src/test/java/com/example/demo/service.
- The CartServiceTest in the service source folder is not a valid test location.
- Spring Boot 4.1.x API assumptions should be verified by building and running tests.
