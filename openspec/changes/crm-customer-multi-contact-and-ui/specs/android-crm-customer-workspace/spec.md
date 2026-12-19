## Purpose

Defines the Android customer-area behavior: scope labels per role, the contact-arrangement list title and card expiry display, assignment entry layout, detail section layout, form fields, and separator rendering for empty fields.

## ADDED Requirements

### Requirement: Employee customer scopes and founder labels
On the employee account, the customer area SHALL NOT show the '我负责的客户' scope. On the founder account, the scope labels '下属负责的客户' and '我负责的客户' SHALL be displayed as '下属跟进客户' and '本人跟进客户' respectively.

#### Scenario: Employee scope list
- **WHEN** an employee opens the customer area
- **THEN** the '我负责的客户' scope is not present

#### Scenario: Founder scope labels
- **WHEN** a founder opens the customer area
- **THEN** scopes are labeled '全部客户', '本人跟进客户', and '下属跟进客户' as applicable

### Requirement: Contact arrangement list and card
The customer list title SHALL be '联系安排'. Each customer card MUST display the contact expiry deadline (有效期截止日期) when present. On an employee account, the card SHALL show only the expiry deadline and SHALL NOT display a '联系人：XXX' or '无联系人' row. On a founder account, the card MUST show the tappable '联系人：XXX' text, MUST label the assignment action as '分配联系人', and the card SHALL route to assignment details. Cards SHALL NOT display a '查看档案' action.

#### Scenario: Card shows expiry
- **WHEN** a customer card is rendered for a customer with a contact expiry
- **THEN** the card shows that expiry deadline

#### Scenario: Employee card omits contact row
- **WHEN** a customer card is rendered on an employee account
- **THEN** the card shows the expiry deadline without a '联系人：XXX' or '无联系人' row

#### Scenario: Contact text opens assignment detail
- **WHEN** a founder taps the '联系人：XXX' text or '分配联系人' action on a customer card
- **THEN** the assignment detail screen for that customer is shown

#### Scenario: Card omits profile action
- **WHEN** a customer card is rendered
- **THEN** there is no '查看档案' button on the card

### Requirement: Assignment entry layout
The customer detail top bar SHALL NOT show a '分配联系人' button. Assignment MUST be reachable from the card and, once assigned, it MUST remain possible to add more employees to the same customer. The assignment screen MUST support selecting multiple employees and MUST require a non-blank service instruction. Only a user whose capabilities allow customer assignment (founder) may assign contacts; employees MUST NOT be offered the assignment entry.

#### Scenario: No top bar assignment button
- **WHEN** a customer detail is rendered
- **THEN** there is no '分配联系人' action in the top bar

#### Scenario: Add employee to already assigned customer
- **WHEN** a user opens assignment detail for an already assigned customer and adds another employee while keeping existing ones
- **THEN** the new employee is added without removing existing contacts

#### Scenario: Blank service instruction blocked on Android
- **WHEN** a user leaves the service instruction blank and saves an assignment
- **THEN** the save is rejected with a visible error

#### Scenario: Employee cannot assign contacts
- **WHEN** an employee opens the customer list
- **THEN** the assignment action is not offered

### Requirement: New customer form fields
The new customer form SHALL reveal a required specific-source input when '其他' is selected for source. The membership section SHALL start with the 会员到期日 selector when 是否为会员 is '是', and SHALL show 会员编号, 会员备注, 会员权益已省金额, 活动参与次数, and 未中奖次数 in that state. When 是否为会员 is '否', the membership detail inputs (会员到期日, 会员编号, 会员备注, 会员权益已省金额, 活动参与次数, 未中奖次数) SHALL be hidden. The 商城/order section SHALL include 订单编号, 收货人, 手机号, 收货地址, 交易单号, 快递公司, 快递单号, 商品信息, 订单金额, 实付金额, 订单状态, 下单时间, and 支付状态.

#### Scenario: Other source reveals required input
- **WHEN** a user selects '其他' as the source in the new customer form
- **THEN** a required specific-source input appears below the source options, and saving with it blank shows a visible error

#### Scenario: Membership fields toggle with membership state
- **WHEN** a user selects 是否为会员 '否' or '是' in the new customer form
- **THEN** the membership detail inputs are hidden for '否' and shown for '是'

#### Scenario: Membership expiry is first
- **WHEN** a user selects 是否为会员 '是'
- **THEN** the 会员到期日 selector appears at the top of the membership detail block

#### Scenario: Order fields present
- **WHEN** a user opens the new customer form
- **THEN** the order section shows the thirteen order fields

### Requirement: Detail sections and timeline placement
The customer detail SHALL NOT show '会员权益' or '时间轴' as selectable sections. Timeline records MUST be rendered directly below the customer profile section. The timeline filter SHALL NOT offer '权益使用'.

#### Scenario: No membership benefits or timeline tabs
- **WHEN** a customer detail is rendered
- **THEN** there are no '会员权益' or '时间轴' selectable tabs

#### Scenario: Timeline under profile
- **WHEN** the customer detail's profile section is shown
- **THEN** timeline records are displayed below the profile fields without a separate tab

#### Scenario: Timeline filter excludes service use
- **WHEN** the timeline filter options are shown
- **THEN** '权益使用' is not offered

### Requirement: Separators only between visible fields
The customer profile SHALL render a separator line only between fields that actually display content; empty or hidden fields MUST NOT leave residual separator lines.

#### Scenario: Empty fields produce no extra lines
- **WHEN** a customer has 来源 set to 票务 and empty 联系人, 手机号, and 邮箱
- **THEN** the profile shows a single separator after 来源 and no additional empty lines below it
