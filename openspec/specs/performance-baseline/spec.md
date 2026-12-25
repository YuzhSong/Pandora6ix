# performance-baseline Specification

## Purpose
规范日历等读取接口的本地性能取样、分页完整性和结果解释。将请求延迟与返回记录的完整性一并记录，便于在相同的数据规模和运行条件下比较不同版本。

## Requirements
### Requirement: Isolated reproducible HTTP measurements
The performance tool SHALL create its own loopback backend and random test database and SHALL record dataset sizes, environment, raw latency samples, response bytes and errors without persisting credentials in evidence.

#### Scenario: Run a baseline
- **WHEN** the tool runs on a packaged backend
- **THEN** it measures 100, 1000 and 10000 synthetic approved tasks using the real HTTP read endpoints and stops its own backend on exit

### Requirement: Completeness and honest reporting
The report SHALL verify all calendar pages using unique task IDs and distinguish local API measurements from production, Android rendering and write throughput.

#### Scenario: First page is smaller than dataset
- **WHEN** there are 10000 matching tasks and the client requests 100
- **THEN** evidence records the first-page size, totalCount, cursor presence and complete traversal count without treating a fast partial response as complete display
