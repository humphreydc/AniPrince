package com.example.aniprince.data.repo;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.domain.BrowseSort;
import com.example.aniprince.data.domain.KeywordIndexer;
import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentSnapshot;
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
     * Active products filtered by category, unit, availability and a search word, in the chosen
     * order. Sorting and paging both happen in the Firestore query, so every page continues the
     * same ordered list: pass the last product id of a page as {@code after} for the next page.
     * Each filter and sort combination needs a composite index in firebase/firestore.indexes.json.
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
            BrowseSort sort = BrowseSort.orDefault(f.sort());
            q = q.orderBy(sort.field(), sort.descending() ? Query.Direction.DESCENDING : Query.Direction.ASCENDING);
            if (f.after() != null && !f.after().isEmpty()) {
                DocumentSnapshot last = Fs.await(db.collection(Fs.PRODUCTS).document(f.after()).get());
                if (!last.exists()) {
                    throw AppException.notFound("Product");
                }
                q = q.startAfter(last);
            }
            return Fs.await(q.limit(BrowseSort.pageSize(f.limit())).get()).toObjects(Product.class);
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
