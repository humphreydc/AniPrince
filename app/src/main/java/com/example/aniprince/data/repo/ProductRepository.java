package com.example.aniprince.data.repo;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.domain.KeywordIndexer;
import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Reads products: browsing for buyers, and a farmer's own products as the co-op listed them.
 * Co-op staff create and edit products, prices and stock outside the app, so there are no
 * product writes here. Buyers' stock changes happen in {@link OrderRepository}.
 */
public class ProductRepository {

    private static final int MAX_LIST = 100;

    private final FirebaseFirestore db;
    private final LongSupplier clock;

    public ProductRepository() {
        this(FirebaseFirestore.getInstance(), System::currentTimeMillis);
    }

    public ProductRepository(FirebaseFirestore db, LongSupplier clock) {
        this.db = db;
        this.clock = clock;
    }

    // ----------------------------------------------------------------------------------- reads

    public Task<Product> get(String productId) {
        return Fs.background(() -> {
            Product p = Fs.await(db.collection(Fs.PRODUCTS).document(productId).get()).toObject(Product.class);
            if (p == null) {
                throw AppException.notFound("Product");
            }
            return p;
        });
    }

    /**
     * Active products filtered by category, unit, availability and a search word, sorted by name.
     * Pass the last product id of a page as {@code after} for the next page.
     */
    public Task<List<Product>> browse(Commands.BrowseFilter f) {
        return Fs.background(() -> {
            Query q = db.collection(Fs.PRODUCTS).whereEqualTo("status", ProductStatus.ACTIVE.name());
            if (f.category() != null) {
                q = q.whereEqualTo("category", f.category().name());
            }
            if (f.unit() != null) {
                q = q.whereEqualTo("unit", f.unit().name());
            }
            if (f.inStockOnly()) {
                q = q.whereEqualTo("inStock", true);
            }
            String token = KeywordIndexer.searchToken(f.search());
            if (token != null) {
                q = q.whereArrayContains("searchKeywords", token);
            }
            List<Product> list = Fs.await(q.get()).toObjects(Product.class);
            list.sort((a, b) -> Objects.compare(a.getNameLower(), b.getNameLower(), Comparator.nullsLast(Comparator.naturalOrder())));
            int max = f.limit() <= 0 ? 20 : Math.min(f.limit(), 50);
            return list.size() > max ? list.subList(0, max) : list;
        });
    }

    public Task<List<Product>> listMine(AuthUser user) {
        return Fs.background(() -> {
            List<Product> list = Fs.await(db.collection(Fs.PRODUCTS)
                    .whereEqualTo("farmerId", user.requireFarmer().uid())
                    .get()).toObjects(Product.class);
            list.sort((a, b) -> Objects.compare(b.getCreatedAt(), a.getCreatedAt(), Comparator.nullsLast(Comparator.naturalOrder())));
            return list.size() > MAX_LIST ? list.subList(0, MAX_LIST) : list;
        });
    }
}
