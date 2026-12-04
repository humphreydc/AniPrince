package com.example.aniprince;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.example.aniprince.data.domain.Qty;
import com.example.aniprince.data.model.Order;
import com.example.aniprince.data.model.OrderLine;
import com.example.aniprince.data.model.Product;

/** Fills the list rows used on several screens. */
final class Rows {

    private Rows() {
    }

    static View product(Activity a, ViewGroup parent, Product p) {
        View row = Ui.inflate(parent, R.layout.item_product);
        Ui.photo(row, p.getPhotoUrls(), p.getCategory());
        Ui.set(row, R.id.tvName, p.getName());
        Ui.set(row, R.id.tvFarm, p.getPackContents() != null && !p.getPackContents().isEmpty()
                ? p.getFarmName() + " · " + p.getPackContents()
                : p.getFarmName() + (p.getFarmMunicipality() == null ? "" : " · " + p.getFarmMunicipality()));
        Ui.set(row, R.id.tvPrice, Ui.price(p.getPriceCentavos(), p.getUnit()));
        Ui.set(row, R.id.tvStock, p.isInStock()
                ? Ui.qty(p.getAvailableHundredths(), p.getUnit()) + " left" : "Out of stock");
        Ui.set(row, R.id.tvCategory, p.getCategory().label());
        row.setOnClickListener(v -> ProductDetailActivity.open(a, p.getId()));
        return row;
    }

    static View order(Activity a, ViewGroup parent, Order o) {
        View row = Ui.inflate(parent, R.layout.item_order);
        Ui.set(row, R.id.tvOrderNo, o.getOrderNo());
        Ui.set(row, R.id.tvParty, o.getFarmName() != null ? o.getFarmName()
                : (o.getFulfillment() == null ? "" : Ui.fulfillment(o.getFulfillment())
                + (o.getOrderReceiptNo() == null ? "" : " · " + o.getOrderReceiptNo())));
        Ui.set(row, R.id.tvItems, summary(o));
        Ui.set(row, R.id.tvDate, Ui.date(o.getPlacedAt()));
        Ui.set(row, R.id.tvTotal, Ui.money(o.getTotalCentavos()));
        TextView status = row.findViewById(R.id.tvStatus);
        status.setText(Ui.status(o.getStatus()));
        status.setBackgroundResource(Ui.statusBackground(o.getStatus()));
        row.setOnClickListener(v -> OrderDetailActivity.open(a, o.getId()));
        return row;
    }

    static View row(ViewGroup parent, String title, String subtitle, String meta) {
        View row = Ui.inflate(parent, R.layout.item_row);
        Ui.set(row, R.id.tvRowTitle, title);
        TextView sub = row.findViewById(R.id.tvRowSubtitle);
        sub.setText(subtitle == null ? "" : subtitle);
        sub.setVisibility(subtitle == null || subtitle.isEmpty() ? View.GONE : View.VISIBLE);
        Ui.set(row, R.id.tvRowMeta, meta == null ? "" : meta);
        return row;
    }

    static String summary(Order o) {
        StringBuilder b = new StringBuilder();
        for (String id : o.getProductIds()) {
            OrderLine l = o.getItems().get(id);
            if (l == null) {
                continue;
            }
            if (b.length() > 0) {
                b.append(", ");
            }
            b.append(Qty.format(l.getQuantityHundredths())).append(' ')
                    .append(l.getUnit() == null ? "" : l.getUnit().symbol()).append(' ')
                    .append(l.getProductName());
        }
        return b.toString();
    }
}
