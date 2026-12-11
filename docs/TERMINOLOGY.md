# AniPrince terminology and roles

One word for one thing, in the app, the customer website, the staff website, receipts and the
system documentation. Labels follow common e-commerce, marketplace, warehouse and cooperative
usage (Shopify admin, warehouse receiving, marketplace payouts, Philippine co-op and courier usage).

**Only the words people see change.** Stored values (Firestore collections, field names, status
codes such as `INTAKE`, `ACCEPTED`, `buyerName`, `slipNo`, `shareRateBps`) stay as they are, so old
data, the security rules and old app builds keep working. The table's last column maps each word
to its code.

## Actors and roles

| Say | Don't say | Who | Code |
|---|---|---|---|
| **Customer** | buyer, client | Anyone who buys from AniPrince (app or website). Tagalog: *mamimili* | `CUSTOMER` |
| **Business customer** | business buyer | Customer with bulk prices; created by staff | `isBusiness` |
| **Farmer** (member farmer) | seller, supplier, vendor | Co-op member whose goods the co-op sells; read-only in the app | `FARMER` |
| **Courier** | rider, driver | Delivers orders and collects cash on delivery (COD) | `COURIER` |
| **Staff** | employee, operator | Co-op staff using the staff website | `STAFF` |
| **Admin** | owner, superuser | Staff who also manage settings and staff accounts | `ADMIN` |
| **The co-op** (AniPrince Cooperative) | the association | The organization itself | — |

## Staff website sections

Grouped like standard commerce admin panels (Shopify: Orders, Products, Customers, Analytics,
Settings) plus the co-op's own work (receiving goods from farmers, farmer payouts).

| Group | Pages |
|---|---|
| Overview | Dashboard |
| Sales | Orders, Payments & refunds |
| Inventory | Receiving, Products, Expiring stock |
| Finance | Payouts, Donations |
| People | Farmers, Customers, Couriers |
| Engagement | Reviews, Community |
| Analytics | Reports |
| Administration (admin only) | Settings, Staff accounts |

## Terms

| Say | Don't say | Meaning | Code |
|---|---|---|---|
| **Receiving**, receive stock, stock received | intake | Recording goods a farmer brings in; creates or restocks a product | `intakes`, `INTAKE` |
| **Product** | listing | One farmer's product in one pack size, with price and stock | `products` |
| **Expiring stock** | unsold goods (staff side) | Stock near or past its sell-by date | — |
| **Returned to farmer**, **Spoiled** | | Stock that left without a sale; earns nothing | `RETURNED`, `SPOILED` |
| **Returns & spoilage** | unsold goods (English, farmer app) | Farmer's list of returned and spoiled goods. Tagalog keeps *Hindi naibenta* | — |
| **Stock adjustment** | | Manual stock correction with a reason | `ADJUST` |
| **Sell-by date** | expiry | Last day the co-op sells a product | `sellByDate` |
| **Markdown** | | Lower price for near sell-by stock, with the farmer's agreement | — |
| **Order statuses**: Pending, **Confirmed**, **Declined**, Ready for pickup, Out for delivery, Completed, Cancelled | Accepted, Rejected | Order life cycle | `PENDING`, `ACCEPTED`, `REJECTED`, … |
| Staff actions: **Confirm order**, **Decline** | Accept, Reject | | |
| **Payment statuses**: Unpaid, Paid, Refund pending, Refunded | Not paid yet | | `paymentStatus` |
| **Cash on delivery (COD)** | | Cash the courier collects at the door | `CASH` + courier |
| **Cash remittance**, remit | hand over, handover | Courier giving collected cash to the co-op; staff confirm it | `cashRemittedAt` |
| **Delivery statuses**: Assigned, Picked up, Delivered, Delivery failed (attempt N) | To pick up, Courier has it, couldn't deliver | Courier's progress | `deliveryStatus` |
| **Picked up** (pickup orders) | collected | Customer took the order at the co-op | `COMPLETED` |
| **Pickup** (noun), pick up (verb) | | Customer collects at the co-op | `PICKUP` |
| **Payout** | | Money the co-op pays a farmer for sold goods | `payouts` |
| **Payout statement** (statement no. PS-…) | payout slip | The farmer's record of one payout | `slipNo` |
| **Gross sales** | sales value | What customers paid for the farmer's goods | `saleCentavos` |
| **Co-op commission** | association share | The co-op's percentage of gross sales | `shareRateBps` |
| **Net payout / Earnings** | | Gross sales minus commission | `earningCentavos` |
| **Pending balance** | | Earned but not yet paid out | — |
| **Order number** | | `orderNo` | |
| **Official receipt (OR)** | | Payment receipt number | `receiptNo` |
| **Staff accounts** | | Admin page for staff and admin users, with the audit log | `users` |

## Rules for new text

- Every new user-visible string uses the words above. App strings also need a `values-tl` entry.
- Don't rename stored codes or collections to match; map them to these labels in the UI.
