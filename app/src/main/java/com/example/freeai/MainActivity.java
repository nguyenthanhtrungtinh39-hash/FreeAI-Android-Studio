package com.example.freeai;

import android.app.Activity;
import android.os.Bundle;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private EditText briefInput;
    private SharedPreferences prefs;
    private final int ink = Color.rgb(25, 34, 53);
    private final int muted = Color.rgb(99, 111, 133);
    private final int accent = Color.rgb(83, 91, 235);

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private void space(LinearLayout parent, int height) {
        View v = new View(this);
        parent.addView(v, new LinearLayout.LayoutParams(1, dp(height)));
    }

    private Button button(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(Color.WHITE);
        b.setBackground(shape(accent, 14));
        b.setPadding(dp(16), dp(8), dp(16), dp(8));
        return b;
    }

    private void copy(String label, String prompt) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText(label, prompt));
        Toast.makeText(this, "Đã sao chép prompt " + label, Toast.LENGTH_SHORT).show();
    }

    private String brief() {
        String value = briefInput.getText().toString().trim();
        if (value.isEmpty()) return "Chưa có mô tả dự án. Hãy hỏi người dùng để làm rõ mục tiêu, tính năng và giao diện trước khi viết code.";
        return value;
    }

    private String promptFor(String role) {
        String common = "DỰ ÁN:\n" + brief() + "\n\n";
        if ("UI Designer".equals(role)) {
            return common + "VAI TRÒ: UI/UX Designer Android. Hãy đề xuất luồng màn hình, bố cục, màu sắc, trạng thái rỗng/lỗi/loading và khả năng dùng trên điện thoại. Ưu tiên giao diện dễ thao tác, hỗ trợ màn hình nhỏ. Trước tiên hãy đưa đặc tả rõ ràng; chưa tự ý đổi mục tiêu dự án.";
        }
        if ("Android Developer".equals(role)) {
            return common + "VAI TRÒ: Android Developer. Hãy triển khai bằng Java Android native, tương thích minSdk 23 và cấu hình Gradle hiện tại. Trả về danh sách file cần tạo/sửa và nội dung đầy đủ từng file. Không dùng API key trả phí, không thêm thư viện không cần thiết. Không giả định đã sửa GitHub; nêu rõ cách kiểm thử và giới hạn.";
        }
        return common + "VAI TRÒ: Senior Android Code Reviewer. Kiểm tra lỗi biên dịch, crash, quyền Android, bảo mật, vòng đời Activity, hiệu năng và tương thích minSdk 23. Nêu lỗi theo mức độ nghiêm trọng, chỉ ra file/dòng liên quan và đề xuất bản sửa cụ thể. Không tuyên bố đã chạy build nếu chưa có log build.";
    }

    private void addAgentCard(LinearLayout parent, String number, String role, String description) {
        LinearLayout card = column();
        card.setPadding(dp(16), dp(15), dp(16), dp(15));
        card.setBackground(shape(Color.WHITE, 18));
        TextView heading = text(number + "  " + role, 17, ink, true);
        TextView detail = text(description, 13, muted, false);
        detail.setLineSpacing(dp(2), 1.0f);
        Button action = button("Sao chép prompt");
        action.setOnClickListener(v -> copy(role, promptFor(role)));
        card.addView(heading);
        space(card, 6);
        card.addView(detail);
        space(card, 10);
        card.addView(action);
        parent.addView(card, new LinearLayout.LayoutParams(-1, -2));
        space(parent, 12);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("freeai_workspace", MODE_PRIVATE);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(245, 247, 252));
        LinearLayout root = column();
        root.setPadding(dp(20), dp(24), dp(20), dp(28));
        scroll.addView(root);

        TextView brand = text("FREEAI  /  ANDROID STUDIO", 12, accent, true);
        root.addView(brand);
        space(root, 8);
        root.addView(text("Xưởng làm app bằng AI", 26, ink, true));
        space(root, 6);
        TextView intro = text("Chia việc cho 3 AI theo từng vai trò. Không cần API key: sao chép prompt, gửi vào AI miễn phí bạn đang dùng, rồi đưa kết quả về GitHub.", 14, muted, false);
        intro.setLineSpacing(dp(3), 1.0f);
        root.addView(intro);
        space(root, 14);

        TextView status = text("●  WORKSPACE SẴN SÀNG     •     NO API KEY", 11, Color.rgb(28, 137, 91), true);
        status.setPadding(dp(12), dp(10), dp(12), dp(10));
        status.setBackground(shape(Color.rgb(226, 246, 237), 12));
        root.addView(status);
        space(root, 22);

        root.addView(text("01  MÔ TẢ DỰ ÁN", 13, muted, true));
        space(root, 8);
        briefInput = new EditText(this);
        briefInput.setTextSize(14);
        briefInput.setTextColor(ink);
        briefInput.setHintTextColor(Color.rgb(150, 158, 174));
        briefInput.setHint("Ví dụ: Tạo app quản lý công việc có đăng nhập, danh sách việc, nhắc lịch...");
        briefInput.setGravity(Gravity.TOP | Gravity.START);
        briefInput.setMinLines(5);
        briefInput.setPadding(dp(14), dp(13), dp(14), dp(13));
        briefInput.setBackground(shape(Color.WHITE, 16));
        briefInput.setText(prefs.getString("brief", ""));
        root.addView(briefInput, new LinearLayout.LayoutParams(-1, -2));
        space(root, 8);

        Button save = button("Lưu mô tả trên điện thoại");
        save.setOnClickListener(v -> {
            prefs.edit().putString("brief", briefInput.getText().toString()).apply();
            Toast.makeText(this, "Đã lưu mô tả dự án", Toast.LENGTH_SHORT).show();
        });
        root.addView(save);
        space(root, 22);

        root.addView(text("02  ĐỘI AI CỦA BẠN", 13, muted, true));
        space(root, 10);
        addAgentCard(root, "A", "UI Designer", "Thiết kế màn hình, bố cục, màu sắc và luồng sử dụng.");
        addAgentCard(root, "B", "Android Developer", "Viết Java, tạo tính năng và hướng dẫn tích hợp từng file.");
        addAgentCard(root, "C", "Code Reviewer", "Rà lỗi, bảo mật, crash và kiểm tra tính tương thích.");

        TextView footer = text("GitHub lưu mã nguồn • Actions build APK\nAI bên ngoài không được tự gọi khi chưa có tích hợp/API.", 12, muted, false);
        footer.setGravity(Gravity.CENTER);
        root.addView(footer);
        setContentView(scroll);
    }
}
