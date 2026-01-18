# Microservices Order Management System

A comprehensive Spring Boot microservices demonstration featuring Apache Kafka, gRPC, Circuit Breaker pattern (Resilience4j), and real-time monitoring dashboard.

## 🏗️ Architecture Overview

The system consists of 5 independently deployable microservices:

1. **Dashboard Service** (Port 9084) - Spring Boot Admin monitoring dashboard
2. **Order Service** (Port 9080) - Central orchestrator with REST API
3. **Payment Service** (Port 9081, gRPC 9090) - Wallet management via gRPC
4. **Inventory Service** (Port 9082) - Stock management
5. **Notification Service** (Port 9083) - User notifications

### Communication Patterns

- **gRPC**: Order Service ↔ Payment Service (balance check with circuit breaker)
- **Apache Kafka**: All other service-to-service communication (async events)

### Kafka Topics

- `order-created` - Order Service → Inventory Service
- `order-confirmed` - Inventory Service → Notification Service
- `payment-failed` - Payment Service → Notification Service
- `inventory-failed` - Inventory Service → Order Service & Notification
- `refund-requested` - Order Service → Payment Service
- `refund-completed` - Payment Service → Notification Service

## 📋 Prerequisites

- **Java 17** or higher
- **Maven 3.8+**
- **Docker & Docker Compose** (for Kafka)

## 🚀 Getting Started

### Step 1: Start Kafka Infrastructure

```bash
docker-compose up -d
```

This starts:

- Zookeeper (port 2181)
- Kafka (port 9092)
- Kafka UI (port 18080) - Access at http://localhost:18080

Wait 15-20 seconds for Kafka to be fully ready.

### Step 2: Build All Services

```bash
mvn clean package -DskipTests
```

This compiles all services and generates gRPC stubs from proto files.

### Step 3: Start Services

Open **5 separate terminal windows** and start each service:

**Terminal 1 - Dashboard Service**

```bash
cd dashboard-service
java -jar target/dashboard-service-0.0.1-SNAPSHOT.jar
```

Dashboard available at: http://localhost:9084/admin

**Terminal 2 - Payment Service**

```bash
cd payment-service
java -jar target/payment-service-0.0.1-SNAPSHOT.jar
```

**Terminal 3 - Order Service**

```bash
cd order-service
java -jar target/order-service-0.0.1-SNAPSHOT.jar
```

**Terminal 4 - Inventory Service**

```bash
cd inventory-service
java -jar target/inventory-service-0.0.1-SNAPSHOT.jar
```

**Terminal 5 - Notification Service**

```bash
cd notification-service
java -jar target/notification-service-0.0.1-SNAPSHOT.jar
```

Wait 30-40 seconds for all services to start and register with the dashboard.

### Step 4: Verify All Services

1. **Dashboard**: http://localhost:9084/admin - All 5 services should show as UP (green)
2. **Kafka UI**: http://localhost:18080 - Verify topics are created

## 📊 Mock Data

### How Seed Data is Populated

The system automatically initializes mock data on startup using Spring Boot's `CommandLineRunner`:

**Payment Service - Wallet Data** ([DataInitializer.java](payment-service/src/main/java/com/example/payment/config/DataInitializer.java))

- Checks if wallets exist in the database
- If empty, creates 4 mock user wallets
- Data persists only during the application session (H2 in-memory database)
- Logs: `[PAYMENT] Initializing mock wallet data`

**Inventory Service - Product Data** ([DataInitializer.java](inventory-service/src/main/java/com/example/inventory/config/DataInitializer.java))

- Checks if products exist in the database
- If empty, creates 5 mock products
- Data persists only during the application session (H2 in-memory database)
- Logs: `[INVENTORY] Initializing mock product data`

**Note:** Data is recreated fresh on each service restart since H2 databases are in-memory.

### Wallet Balances (Payment Service)

- `user1`: $1000.00
- `user2`: $500.00
- `user3`: $2000.00
- `user4`: $50.00

### Product Inventory (Inventory Service)

- `PROD-001` (Laptop): 10 units
- `PROD-002` (Mouse): 50 units
- `PROD-003` (Keyboard): 30 units
- `PROD-004` (Monitor): 5 units
- `PROD-005` (Headphones): 2 units

## 🧪 Testing Scenarios

### Using Postman

Import the Postman collection for quick testing:

1. Open Postman
2. Click **Import** → **Raw Text**
3. Copy the collection JSON from the **Postman Collection** section below
4. All test scenarios are pre-configured with proper headers and body

### Using curl

All test commands below use `curl` for command-line testing.

### Scenario 1: Successful Order Flow

**curl Request:**

```bash
curl -X POST http://localhost:9080/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "userId": "user3",
    "productId": "PROD-001",
    "quantity": 1,
    "amount": 999.99
  }'
```

**Postman Request:**

- Method: `POST`
- URL: `http://localhost:9080/api/orders`
- Headers: `Content-Type: application/json`
- Body (raw JSON):
    ```json
    {
    	"userId": "user3",
    	"productId": "PROD-001",
    	"quantity": 1,
    	"amount": 999.99
    }
    ```

**Expected Response:**

```json
{
	"orderId": "f4229cb4-66d1-495f-99d0-58797ff9a8d4",
	"status": "PAYMENT_CHECKED",
	"message": "Order placed successfully, awaiting inventory confirmation"
}
```

**Expected Flow:**

1. ✅ Order created (PENDING)
2. ✅ Payment service checks balance via gRPC
3. ✅ Balance sufficient → Deduct $999.99 from user3 (balance: $2000.00 → $1000.01)
4. ✅ Order status → PAYMENT_CHECKED
5. ✅ Kafka event published to inventory
6. ✅ Inventory confirms → Stock reduced
7. ✅ Order status → CONFIRMED
8. ✅ Notifications sent at each step

**Verify Order Confirmed:**

```bash
# Wait 3 seconds for async processing
sleep 3

# Get all orders
curl http://localhost:9080/api/orders
```

**Logs to Watch:**

```
[ORDER]     [8e1d9350-...] Received order request from user: user3
[PAYMENT]   [8e1d9350-...] Balance check successful
[PAYMENT]   [8e1d9350-...] Balance deducted successfully. New balance: 1000.01
[INVENTORY] [8e1d9350-...] Stock reduced for product: PROD-001
[NOTIFY]    [8e1d9350-...] Order confirmed notification sent
```

### Scenario 2: Insufficient Balance

**curl Request:**

```bash
curl -X POST http://localhost:9080/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "userId": "user4",
    "productId": "PROD-001",
    "quantity": 1,
    "amount": 999.99
  }'
```

**Expected Response (HTTP 400 Bad Request):**

```json
{
	"orderId": "<generated-id>",
	"status": "FAILED",
	"message": "Insufficient balance for user 'user4'. Required: $999.99, Available: $50.00"
}
```

**Why This Returns 400:** The Order Controller intentionally returns HTTP 400 (Bad Request) for failed orders to indicate the order cannot be processed. This is expected behavior, not an error. The response now includes specific details about available vs. required balance.

**Expected Flow:**

1. ✅ Order created (PENDING)
2. ✅ Payment check → Insufficient balance (user4 has only $50.00)
3. ✅ Order status → FAILED
4. ✅ Payment failed event published
5. ✅ No inventory interaction
6. ✅ Notification sent to user
7. ✅ Response includes exact balance details (Required: $999.99, Available: $50.00)

**Logs to Watch:**

```
[PAYMENT] [d9e046ae-...] Insufficient balance. Required: 999.99, Available: 50.00
[ORDER]   [d9e046ae-...] Insufficient balance for user: user4. Required: 999.99, Available: 50.00
```

### Scenario 3: Inventory Out of Stock

**curl Request:**

```bash
curl -X POST http://localhost:9080/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "userId": "user3",
    "productId": "PROD-005",
    "quantity": 10,
    "amount": 500.00
  }'
```

**Expected Flow:**

1. ✅ Order created (PENDING)
2. ✅ Payment successful ($500 deducted from user3)
3. ✅ Inventory check → Insufficient stock (only 2 units available)
4. ✅ Inventory publishes failure event with detailed message
5. ✅ Order service triggers refund
6. ✅ Payment service refunds $500 to user3
7. ✅ Order status → REFUNDED
8. ✅ Notifications sent

**Logs to Watch:**

```
[INVENTORY] Insufficient stock. Available: 2, Required: 10
[INVENTORY] Published inventory-failed event with reason: "Insufficient stock for product 'PROD-005' (Headphones). Available: 2, Required: 10"
[ORDER]     Processing inventory failure - will trigger refund
[PAYMENT]   Refund processed. New balance: 1500.01
```

### Scenario 4: Circuit Breaker - Payment Service Down

**Steps:**

1. Stop Payment Service (Press Ctrl+C in Payment Service terminal)
2. Wait 10 seconds for circuit to open
3. Try to place an order:

**curl Request:**

```bash
curl -X POST http://localhost:9080/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "userId": "user1",
    "productId": "PROD-002",
    "quantity": 1,
    "amount": 25.00
  }'
```

**Expected Response:**

```json
{
	"orderId": null,
	"status": "FAILED",
	"message": "Payment service is currently unavailable. Please try again later."
}
```

**Key Points:**

- ❌ No gRPC call attempted (circuit is OPEN)
- ❌ No inventory interaction
- ✅ Fast failure response
- ✅ Dashboard shows Payment Service as DOWN (red)
- ✅ Circuit breaker metrics visible in dashboard

**To Test Circuit Recovery:**

1. Restart Payment Service:
    ```bash
    cd payment-service
    java -jar target/payment-service-0.0.1-SNAPSHOT.jar
    ```
2. Wait 10 seconds for circuit to close
3. Place another order → Should succeed

### Scenario 5: BigDecimal Precision Verification

This scenario demonstrates that the system uses `BigDecimal` for precise financial calculations.

**curl Requests:**

```bash
# Place first order
curl -X POST http://localhost:9080/api/orders \
  -H "Content-Type: application/json" \
  -d '{"userId": "user1", "productId": "PROD-001", "quantity": 1, "amount": 999.99}'

# Place second order
curl -X POST http://localhost:9080/api/orders \
  -H "Content-Type: application/json" \
  -d '{"userId": "user1", "productId": "PROD-002", "quantity": 1, "amount": 0.99}'
```

**Expected Balance Calculations:**

- Initial balance: $1000.00
- After 1st order: $1000.00 - $999.99 = **$0.01** (exact!)
- After 2nd order: **Error - Insufficient balance**

**Why BigDecimal Matters:**

- With `Double`: 1000.0 - 999.99 = 0.009999999999990905 ❌ (floating point error)
- With `BigDecimal`: 1000.00 - 999.99 = 0.01 ✅ (exact)

**Check Logs:**

```
[PAYMENT] Balance deducted successfully. New balance: 0.01
```

## � Postman Collection

Import this collection into Postman for quick testing:

```json
{
	"info": {
		"name": "Microservices Order Management",
		"description": "API testing for Spring Boot microservices demo",
		"schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json"
	},
	"item": [
		{
			"name": "Place Order - Success (user3)",
			"request": {
				"method": "POST",
				"header": [
					{
						"key": "Content-Type",
						"value": "application/json"
					}
				],
				"body": {
					"mode": "raw",
					"raw": "{\n  \"userId\": \"user3\",\n  \"productId\": \"PROD-001\",\n  \"quantity\": 1,\n  \"amount\": 999.99\n}"
				},
				"url": {
					"raw": "http://localhost:9080/api/orders",
					"protocol": "http",
					"host": ["localhost"],
					"port": "9080",
					"path": ["api", "orders"]
				}
			}
		},
		{
			"name": "Place Order - Insufficient Balance (user4)",
			"request": {
				"method": "POST",
				"header": [
					{
						"key": "Content-Type",
						"value": "application/json"
					}
				],
				"body": {
					"mode": "raw",
					"raw": "{\n  \"userId\": \"user4\",\n  \"productId\": \"PROD-001\",\n  \"quantity\": 1,\n  \"amount\": 999.99\n}"
				},
				"url": {
					"raw": "http://localhost:9080/api/orders",
					"protocol": "http",
					"host": ["localhost"],
					"port": "9080",
					"path": ["api", "orders"]
				}
			}
		},
		{
			"name": "Place Order - Out of Stock (PROD-005)",
			"request": {
				"method": "POST",
				"header": [
					{
						"key": "Content-Type",
						"value": "application/json"
					}
				],
				"body": {
					"mode": "raw",
					"raw": "{\n  \"userId\": \"user3\",\n  \"productId\": \"PROD-005\",\n  \"quantity\": 10,\n  \"amount\": 500.00\n}"
				},
				"url": {
					"raw": "http://localhost:9080/api/orders",
					"protocol": "http",
					"host": ["localhost"],
					"port": "9080",
					"path": ["api", "orders"]
				}
			}
		},
		{
			"name": "Get All Orders",
			"request": {
				"method": "GET",
				"header": [],
				"url": {
					"raw": "http://localhost:9080/api/orders",
					"protocol": "http",
					"host": ["localhost"],
					"port": "9080",
					"path": ["api", "orders"]
				}
			}
		},
		{
			"name": "Get Order by ID",
			"request": {
				"method": "GET",
				"header": [],
				"url": {
					"raw": "http://localhost:9080/api/orders/{{orderId}}",
					"protocol": "http",
					"host": ["localhost"],
					"port": "9080",
					"path": ["api", "orders", "{{orderId}}"]
				}
			}
		}
	]
}
```

**How to Import:**

1. Open Postman
2. Click **Import** button (top left)
3. Select **Raw text** tab
4. Paste the JSON above
5. Click **Import**
6. All 5 requests will be available in the collection

## �🛑 Stopping Services

### Stop All Services

1. **Stop Java Services**: Press `Ctrl+C` in each of the 5 terminals running the services

2. **Stop Docker Containers**:
    ```bash
    docker-compose down
    ```

### Clean Build Artifacts (Optional)

```bash
mvn clean
```

This removes all `target/` directories and compiled artifacts.

## 📈 Monitoring & Observability

### Spring Boot Admin Dashboard (http://localhost:9084/admin)

**Features:**

- Real-time service health status
- Circuit breaker state and metrics
- JVM memory, CPU, threads
- HTTP request metrics
- Kafka consumer lag
- H2 database connection pools
- Environment properties
- Log level management (change on-the-fly)

**Circuit Breaker Metrics:**

- Access: Dashboard → Order Service → Details → Metrics
- Look for: `resilience4j.circuitbreaker.state`
- Values: CLOSED (normal), OPEN (failing), HALF_OPEN (testing)

### H2 Database Consoles

Each service has an in-memory H2 database:

- Order Service: http://localhost:9080/h2-console
- Payment Service: http://localhost:9081/h2-console
- Inventory Service: http://localhost:9082/h2-console
- Notification Service: http://localhost:9083/h2-console

**Connection Details:**

- JDBC URL: `jdbc:h2:mem:{servicename}db`
- Username: `sa`
- Password: (empty)

### Kafka UI (http://localhost:18080)

**Features:**

- View all topics and messages
- Monitor consumer groups
- Check consumer lag
- Inspect message content

## 🔍 Log Correlation

All logs include correlation IDs for request tracing:

```
[ORDER]     [correlation-id: abc-123] Received order request
[PAYMENT]   [correlation-id: abc-123] Checking balance via gRPC
[INVENTORY] [correlation-id: abc-123] Processing order
[NOTIFY]    [correlation-id: abc-123] Sending notification
```

Log files are created in `logs/` directory for each service:

- `dashboard-service/logs/dashboard-service.log`
- `order-service/logs/order-service.log`
- `payment-service/logs/payment-service.log`
- `inventory-service/logs/inventory-service.log`
- `notification-service/logs/notification-service.log`

## 🛠️ Configuration

### Resilience4j Circuit Breaker Configuration

The Order Service uses Resilience4j circuit breaker to protect against Payment Service failures and provide fast failure responses.

**Configuration ([application.yml](order-service/src/main/resources/application.yml)):**

```yaml
resilience4j:
    circuitbreaker:
        configs:
            default:
                slidingWindowSize: 10
                failureRateThreshold: 50
                waitDurationInOpenState: 10s
                permittedNumberOfCallsInHalfOpenState: 3
                automaticTransitionFromOpenToHalfOpenEnabled: true
        instances:
            paymentService:
                baseConfig: default
                recordExceptions:
                    - io.grpc.StatusRuntimeException
```

**Parameter Explanations:**

| Parameter                                      | Value                    | Explanation                                                                                                                            |
| ---------------------------------------------- | ------------------------ | -------------------------------------------------------------------------------------------------------------------------------------- |
| `slidingWindowSize`                            | 10                       | Tracks the last **10 calls** to determine failure rate. Acts as a rolling window.                                                      |
| `failureRateThreshold`                         | 50                       | Opens circuit if **50% or more** of calls in the window fail.                                                                          |
| `waitDurationInOpenState`                      | 10s                      | Circuit stays **OPEN for 10 seconds** before attempting recovery. During this time, all calls fail fast without attempting gRPC calls. |
| `permittedNumberOfCallsInHalfOpenState`        | 3                        | When transitioning from OPEN → HALF_OPEN, allows **3 test calls** to check if service recovered.                                       |
| `automaticTransitionFromOpenToHalfOpenEnabled` | true                     | Automatically moves from OPEN → HALF_OPEN after wait duration (no manual intervention needed).                                         |
| `recordExceptions`                             | `StatusRuntimeException` | Treats gRPC exceptions as failures for circuit breaker metrics.                                                                        |

**Circuit States:**

1. **CLOSED (Normal)** 🟢
    - All calls go through to Payment Service
    - Failure rate monitored in sliding window
    - Transitions to OPEN if failure rate ≥ 50%

2. **OPEN (Failing)** 🔴
    - All calls immediately fail without contacting Payment Service
    - Returns fallback response: `"Payment service is currently unavailable"`
    - Stays open for 10 seconds
    - Automatically transitions to HALF_OPEN after 10s

3. **HALF_OPEN (Testing)** 🟡
    - Allows 3 test calls to check if service recovered
    - If all 3 succeed → Transitions to CLOSED (normal operation resumed)
    - If any fail → Back to OPEN for another 10s

**Visual Flow:**

```
┌─────────┐  50% failures   ┌──────────┐  wait 10s   ┌────────────┐
│ CLOSED  │ ───────────────>│   OPEN   │ ──────────> │ HALF_OPEN  │
│ (Normal)│                 │ (Failing)│             │  (Testing) │
└─────────┘                 └──────────┘             └────────────┘
     ^                                                      │
     │                                                      │
     └─── 3 successful test calls ─────────────────────────┘
```

**Usage in Code ([OrderService.java](order-service/src/main/java/com/example/order/service/OrderService.java)):**

```java
@CircuitBreaker(name = "paymentService", fallbackMethod = "placeOrderFallback")
public OrderResponse placeOrder(OrderRequest request) {
    // Normal logic - calls Payment Service via gRPC
    BalanceResponse balanceResponse = paymentGrpcClient.checkBalance(...);
    // ... process order
}

public OrderResponse placeOrderFallback(OrderRequest request, Exception ex) {
    // Fallback executed when circuit is OPEN or call fails
    return new OrderResponse(
        null,
        "FAILED",
        "Payment service is currently unavailable. Please try again later."
    );
}
```

**Monitoring Circuit State:**

- Access metrics: http://localhost:9084/admin → Order Service → Metrics
- Search for: `resilience4j.circuitbreaker.state`
- Values: `0 = CLOSED`, `1 = OPEN`, `2 = HALF_OPEN`

**Testing Circuit Breaker:**

1. Stop Payment Service
2. Make 5-6 order requests (triggers failure threshold)
3. Circuit opens → Subsequent requests fail fast
4. Restart Payment Service
5. Wait 10 seconds → Circuit moves to HALF_OPEN
6. Next 3 requests test recovery → Circuit closes

**Benefits:**

- ✅ **Fast Failure**: No waiting for timeouts when service is down
- ✅ **Service Protection**: Prevents cascading failures
- ✅ **Automatic Recovery**: Self-healing when service comes back
- ✅ **Better UX**: Users get immediate feedback instead of timeouts
- ✅ **Reduced Load**: Doesn't overwhelm failing service with requests

### Simulate Failures

**Inventory Service Failure:**

```yaml
# inventory-service/src/main/resources/application.yml
inventory:
    simulate-failure: true # Set to true to simulate downtime
```

## 🧹 Cleanup

Stop all services:

```bash
# Stop each service with Ctrl+C in respective terminals
# Stop Docker containers
docker-compose down

# Optional: Clean build artifacts
mvn clean
```

## 📝 API Reference

### Order Service REST API

**Place Order**

```http
POST /api/orders
Content-Type: application/json

{
  "userId": "string",
  "productId": "string",
  "quantity": integer,
  "amount": number (BigDecimal)
}

Response Codes:
- 201 Created - Order placed successfully (status: PAYMENT_CHECKED)
- 400 Bad Request - Order failed with detailed error message
```

**Success Response (HTTP 201):**

```json
{
	"orderId": "f4229cb4-66d1-495f-99d0-58797ff9a8d4",
	"status": "PAYMENT_CHECKED",
	"message": "Order placed successfully, awaiting inventory confirmation"
}
```

**Error Response - Insufficient Balance (HTTP 400):**

```json
{
	"orderId": "abc-123",
	"status": "FAILED",
	"message": "Insufficient balance for user 'user4'. Required: $999.99, Available: $50.00"
}
```

**Error Response - Validation Failed (HTTP 400):**

```json
{
	"timestamp": "2026-01-19T01:30:00",
	"status": 400,
	"error": "Validation Failed",
	"message": "Invalid request parameters",
	"validationErrors": {
		"amount": "Amount must be positive",
		"userId": "User ID is required",
		"quantity": "Quantity must be at least 1"
	}
}
```

**Error Response - Circuit Breaker Open (HTTP 400):**

```json
{
	"orderId": null,
	"status": "FAILED",
	"message": "Payment service is currently unavailable. Please try again later."
}
```

**Get All Orders**

```http
GET /api/orders

Response: Array of Order objects with status CONFIRMED, FAILED, or REFUNDED
```

**Get Order by ID**

```http
GET /api/orders/{orderId}

Response Codes:
- 200 OK - Order found
- 404 Not Found - Order ID doesn't exist
```

**Note on Missing Endpoints:**

- `GET /api/orders/history/{userId}` - Not implemented (returns 404)
- Use `GET /api/orders` and filter by userId in your application instead

## 🚨 Error Handling

### Enhanced Error Messages

All HTTP 400 Bad Request responses include detailed error information:

**Business Logic Failures:**

- **Insufficient Balance**: Shows exact required vs. available amounts

    ```json
    {
    	"message": "Insufficient balance for user 'user4'. Required: $999.99, Available: $50.00"
    }
    ```

- **Insufficient Stock**: Shows product details and availability

    ```
    "Insufficient stock for product 'PROD-005' (Headphones). Available: 2, Required: 10"
    ```

- **Circuit Breaker**: Clear message when dependent service is down
    ```json
    {
    	"message": "Payment service is currently unavailable. Please try again later."
    }
    ```

**Validation Failures:**
All validation errors include field-specific messages:

```json
{
	"timestamp": "2026-01-19T01:30:00",
	"status": 400,
	"error": "Validation Failed",
	"message": "Invalid request parameters",
	"validationErrors": {
		"amount": "Amount must be positive",
		"userId": "User ID is required",
		"quantity": "Quantity must be at least 1",
		"productId": "Product ID is required"
	}
}
```

**Implementation:**

- Global exception handler ([GlobalExceptionHandler.java](order-service/src/main/java/com/example/order/exception/GlobalExceptionHandler.java))
- Catches validation errors (`@Valid` annotation failures)
- Returns structured error responses with all validation failures
- Logs all errors for debugging

## 🐛 Troubleshooting

### Common REST API Errors

**Error: HTTP 404 on `/api/orders/history/{userId}`**

- **Cause**: This endpoint doesn't exist in the OrderController
- **Solution**: Use `GET /api/orders` to get all orders, then filter by userId

**Error: HTTP 400 on order placement**

- **Cause**: Expected behavior when order fails (insufficient balance, validation errors)
- **Solution**: Check response message for reason (e.g., "Insufficient balance")
- **Note**: This is not a bug - failed orders intentionally return 400 Bad Request

### Issue: gRPC Connection Failed

**Solution:** Ensure Payment Service is running on port 9090

```bash
# Linux/Mac
netstat -an | grep 9090

# Windows
netstat -an | findstr 9090
```

### Issue: Kafka Topics Not Created

**Solution:** Restart Kafka container

```bash
docker-compose restart kafka
```

### Issue: Circuit Breaker Not Opening

**Solution:**

1. Check logs for gRPC exceptions
2. Verify failure threshold in configuration
3. Ensure enough calls are made (minimum 10 with default config)

### Issue: Services Not Showing in Dashboard

**Solution:**

1. Verify Dashboard Service is running on port 9084
2. Access dashboard at http://localhost:9084/admin (note the `/admin` context path)
3. Check service logs for admin client connection errors
4. Ensure all services have correct dashboard URL in application.yml

### Issue: Port Already in Use

**Solution:**

```bash
# Linux/Mac - Find and kill process using port 9080
lsof -ti:9080 | xargs kill -9

# Windows - Find process
netstat -ano | findstr :9080
# Kill the process (replace PID with actual process ID)
taskkill /PID <PID> /F
```

## 📚 Technologies Used

- **Spring Boot 3.5.9**
- **Java 17**
- **Apache Kafka** - Event-driven communication
- **gRPC** - High-performance RPC
- **Resilience4j** - Circuit breaker implementation
- **Spring Boot Admin** - Monitoring dashboard
- **H2 Database** - In-memory databases
- **Spring Data JPA** - Data persistence
- **Lombok** - Boilerplate reduction
- **Micrometer** - Metrics collection
- **Logback** - Structured logging
- **BigDecimal** - Precise financial calculations

## 🎯 Key Patterns Demonstrated

1. **Microservices Architecture** - Independently deployable services
2. **Event-Driven Architecture** - Kafka-based async communication
3. **Synchronous RPC** - gRPC for real-time balance checks
4. **Circuit Breaker Pattern** - Resilience4j for fault tolerance
5. **Saga Pattern** - Distributed transaction with compensating actions (refund)
6. **CQRS** - Command (REST) and Query (Kafka) separation
7. **Observability** - Centralized monitoring and logging
8. **Service Discovery** - Admin client registration

## 🤝 Contributing

This is a demo project for educational purposes. Feel free to extend it with:

- Authentication & Authorization (OAuth2/JWT)
- API Gateway (Spring Cloud Gateway)
- Service Mesh (Istio)
- Distributed Tracing (Zipkin/Jaeger)
- Kubernetes Deployment
- Integration Tests

## 📄 License

This project is for educational/demonstration purposes.

---

**Built with ❤️ using Spring Boot, Kafka, and gRPC**
