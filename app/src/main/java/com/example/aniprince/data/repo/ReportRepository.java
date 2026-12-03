package com.example.aniprince.data.repo;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.domain.SalesReport;
import com.example.aniprince.data.model.InventoryMovement;
import com.example.aniprince.data.model.Order;
import com.example.aniprince.data.model.OrderStatus;
import com.example.aniprince.data.model.Product;
import com.google.android.gms.tasks.Task;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.function.LongSupplier;

/** Reads a farmer's orders, products and stock log for a period and turns them into a SalesReport. */
public class ReportRepository {

    private final FirebaseFirestore db;
    private final LongSupplier clock;

    public ReportRepository() {
        this(FirebaseFirestore.getInstance(), System::currentTimeMillis);
    }

    public ReportRepository(FirebaseFirestore db, LongSupplier clock) {
        this.db = db;
        this.clock = clock;
    }

    public Task<SalesReport> build(AuthUser user, Date from, Date to) {
        return Fs.background(() -> {
            String uid = user.requireFarmer().uid();
            Timestamp start = new Timestamp(from);
            Timestamp end = new Timestamp(to);
            List<Order> allOrders = Fs.await(db.collection(Fs.ORDERS)
                    .whereEqualTo("farmerId", uid)
                    .get()).toObjects(Order.class);
            List<Order> completed = new ArrayList<>();
            for (Order o : allOrders) {
                if (OrderStatus.COMPLETED.equals(o.getStatus())) {
                    Timestamp ca = o.getCompletedAt();
                    if (ca != null && ca.compareTo(start) >= 0 && ca.compareTo(end) <= 0) {
                        completed.add(o);
                    }
                }
            }
            List<Order> placed = new ArrayList<>();
            for (Order o : allOrders) {
                Timestamp pa = o.getPlacedAt();
                if (pa != null && pa.compareTo(start) >= 0 && pa.compareTo(end) <= 0) {
                    placed.add(o);
                }
            }
            placed.sort((a, b) -> Objects.compare(b.getPlacedAt(), a.getPlacedAt(), Comparator.nullsLast(Comparator.naturalOrder())));

            List<Product> products = Fs.await(db.collection(Fs.PRODUCTS)
                    .whereEqualTo("farmerId", uid)
                    .get()).toObjects(Product.class);
            products.sort((a, b) -> Objects.compare(b.getCreatedAt(), a.getCreatedAt(), Comparator.nullsLast(Comparator.naturalOrder())));

            List<InventoryMovement> movements = Fs.await(db.collection(Fs.MOVEMENTS)
                    .whereEqualTo("farmerId", uid)
                    .get()).toObjects(InventoryMovement.class);
            movements.removeIf(m -> m.getCreatedAt() == null || m.getCreatedAt().compareTo(start) < 0 || m.getCreatedAt().compareTo(end) > 0);
            movements.sort((a, b) -> Objects.compare(b.getCreatedAt(), a.getCreatedAt(), Comparator.nullsLast(Comparator.naturalOrder())));

            return SalesReport.compute(from, to, new Date(clock.getAsLong()), completed, placed, products, movements);
        });
    }
}
