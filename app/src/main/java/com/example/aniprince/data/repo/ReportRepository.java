package com.example.aniprince.data.repo;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.domain.SalesReport;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.SaleLine;
import com.google.android.gms.tasks.Task;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Reads a farmer's sale lines and products for a period and turns them into a SalesReport. The
 * farmer never reads orders, so the report holds sales totals per product, not buyers or orders.
 */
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
            List<SaleLine> sales = Fs.await(db.collection(Fs.SALES)
                    .whereEqualTo("farmerId", uid)
                    .whereGreaterThanOrEqualTo("soldAt", new Timestamp(from))
                    .whereLessThanOrEqualTo("soldAt", new Timestamp(to))
                    .get()).toObjects(SaleLine.class);

            List<Product> products = Fs.await(db.collection(Fs.PRODUCTS)
                    .whereEqualTo("farmerId", uid)
                    .get()).toObjects(Product.class);
            products.sort((a, b) -> Objects.compare(a.getName(), b.getName(), Comparator.nullsLast(Comparator.naturalOrder())));

            return SalesReport.compute(from, to, new Date(clock.getAsLong()), sales, products);
        });
    }
}
