# Entity-Relationship Diagram

The diagram reflects the JPA entities currently under `src/main/java/com/example/demo/Entity`. Column names use the project's normal snake-case naming convention. Fields marked `version` are optimistic-lock versions. Audit/settings tables have no foreign-key relationship in the current model.

```mermaid
erDiagram
    customers {
        BIGINT id PK
        VARCHAR full_name
        VARCHAR phone
        VARCHAR email
        VARCHAR address
        DATETIME created_at
    }

    users {
        BIGINT id PK
        VARCHAR username UK
        VARCHAR password_hash
        VARCHAR password "legacy User entity mapping"
        VARCHAR full_name
        VARCHAR role
        BOOLEAN enabled
        BIGINT customer_id FK_UK
        DATETIME created_at
    }

    categories {
        BIGINT id PK
        VARCHAR name UK
        VARCHAR description
    }

    products {
        BIGINT id PK
        VARCHAR name
        VARCHAR sku UK
        BIGINT category_id FK
        VARCHAR description
        DECIMAL selling_price
        DECIMAL cost_price
        INT stock_quantity
        INT min_stock_alert
        VARCHAR status
        DATETIME created_at
        BIGINT version
    }

    product_images {
        BIGINT id PK
        BIGINT product_id FK
        VARCHAR image_url
        BOOLEAN main_image
    }

    carts {
        BIGINT id PK
        BIGINT customer_id FK_UK
        DATETIME updated_at
    }

    cart_items {
        BIGINT id PK
        BIGINT cart_id FK
        BIGINT product_id FK
        INT quantity
    }

    orders {
        BIGINT id PK
        VARCHAR order_number UK
        BIGINT customer_id FK
        DECIMAL subtotal
        DECIMAL shipping_fee
        DECIMAL total_amount
        VARCHAR payment_method
        VARCHAR status
        BOOLEAN stock_deducted
        VARCHAR shipping_address
        VARCHAR contact_phone
        VARCHAR note
        DATETIME created_at
        DATETIME updated_at
        BIGINT version
    }

    order_items {
        BIGINT id PK
        BIGINT order_id FK
        BIGINT product_id FK
        VARCHAR product_name
        DECIMAL unit_price
        DECIMAL unit_cost
        INT quantity
        DECIMAL line_total
    }

    payments {
        BIGINT id PK
        BIGINT order_id FK
        DECIMAL amount
        VARCHAR method
        VARCHAR status
        VARCHAR reference
        DATETIME paid_at
        DATETIME created_at
    }

    suppliers {
        BIGINT id PK
        VARCHAR name
        VARCHAR phone
        VARCHAR email
        VARCHAR address
    }

    stock_transactions {
        BIGINT id PK
        BIGINT product_id FK
        VARCHAR type
        INT quantity
        INT previous_quantity
        INT new_quantity
        DECIMAL unit_cost
        BIGINT supplier_id FK
        BIGINT order_id FK
        VARCHAR reason
        DATE movement_date
        VARCHAR performed_by
        DATETIME created_at
    }

    expenses {
        BIGINT id PK
        VARCHAR title
        VARCHAR category
        DECIMAL amount
        DATE expense_date
        VARCHAR note
        VARCHAR created_by
        DATETIME created_at
    }

    audit_logs {
        BIGINT id PK
        VARCHAR username
        VARCHAR action
        VARCHAR entity_name
        BIGINT entity_id
        VARCHAR details
        DATETIME created_at
    }

    app_settings {
        VARCHAR setting_key PK
        VARCHAR setting_value
        DATETIME updated_at
    }

    customers ||--o| users : "optional login account"
    customers ||--o| carts : "owns"
    customers ||--o{ orders : places
    categories ||--o{ products : classifies
    products ||--o{ product_images : has
    carts ||--o{ cart_items : contains
    products ||--o{ cart_items : "selected as"
    orders ||--|{ order_items : contains
    products ||--o{ order_items : "ordered as"
    orders ||--o{ payments : has
    products ||--o{ stock_transactions : records
    suppliers o|--o{ stock_transactions : supplies
    orders o|--o{ stock_transactions : "may cause"
```

## Table explanations

| Table | Purpose |
|---|---|
| `users` | Application login identity, role, enabled state and optional customer link. **Current model issue:** `ApplicationUser` and legacy `User` both map this table; one defines `passwordHash`, the other `password`. Consolidate them before treating the physical schema as final. |
| `customers` | Customer contact/profile record, linked to orders and optionally to a login user and cart. |
| `categories` | Product category name and description. |
| `products` | Product catalogue, selling/cost prices, inventory count, status and optimistic-lock version. |
| `product_images` | Product image URLs and main-image flag. |
| `carts` | One persistent cart per customer, with last-updated timestamp. Visitors use session storage instead. |
| `cart_items` | Product and quantity in a cart; `(cart_id, product_id)` has a unique constraint. |
| `orders` | Customer order, totals, workflow/payment method, shipment details and stock-deducted state. |
| `order_items` | Snapshot name/prices/quantity/line total for each product in an order. |
| `payments` | Payment amount/method/status and payment timestamp associated with an order. |
| `suppliers` | Supplier contact data used in inventory receiving. |
| `stock_transactions` | Stock movement history, including before/after quantities and optional supplier/order references. |
| `expenses` | Business expense amount, category/date and creator. |
| `audit_logs` | Application action history. Entity name/id are recorded as values, not foreign keys. |
| `app_settings` | Key/value shop settings and update timestamp. |

The assignment's core tables (`users`, `categories`, `products`, `customers`, `carts`, `cart_items`, `orders`, `order_items`, `payments`) are present. The application also persists supporting tables for images, inventory, suppliers, expenses, audits and settings.
