package com.example.freeai;

import android.app.Activity;
import android.os.Bundle;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private EditText briefInput, resultInput;
    private Spinner stageSpinner, modelSpinner;
    private SharedPreferences prefs;

    private final int bg = Color.rgb(8, 11, 20);
    private final int panel = Color.rgb(17, 23, 38);
    private final int panel2 = Color.rgb(23, 31, 49);
    private final int line = Color.rgb(39, 51, 75);
    private final int white = Color.rgb(239, 244, 255);
    private final int muted = Color.rgb(143, 157, 181);
    private final int cyan = Color.rgb(74, 225, 218);
    private final int violet = Color.rgb(151, 119, 255);

    private final String[] stages = {
        "0 · Lập kế hoạch", "1 · Thiết kế UI/UX", "2 · Lập trình Android",
        "3 · Kiểm tra code", "4 · Sửa lỗi theo review", "5 · Chuẩn bị build APK"
    };
    private final String[] models = {"ChatGPT", "Gemini", "Claude", "DeepSeek"};
    private final String[] packages = {
        "com.openai.chatgpt", "com.google.android.apps.bard",
        "com.anthropic.claude", "com.deepseek.chat"
    };
    private final String[] urls = {
        "https://chatgpt.com/", "https://gemini.google.com/",
        "https://claude.ai/", "https://chat.deepseek.com/"
    };

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable shape(int color, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        else t.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        return t;
    }

    private LinearLayout vertical() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout horizontal() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private void gap(LinearLayout parent, int h) {
        View v = new View(this);
        parent.addView(v, new LinearLayout.LayoutParams(1, dp(h)));
    }

    private LinearLayout card() {
        LinearLayout c = vertical();
        c.setPadding(dp(16), dp(15), dp(16), dp(15));
        c.setBackground(shape(panel, 20, line));
        return c;
    }

    private TextView tag(String value, int color) {
        TextView t = label(value, 10, color, true);
        t.setLetterSpacing(0.08f);
        t.setPadding(dp(10), dp(7), dp(10), dp(7));
        t.setBackground(shape(Color.rgb(25, 37, 54), 30, line));
        return t;
    }

    private Button actionButton(String value, boolean primary) {
        Button b = new Button(this);
        b.setText(value);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setTextColor(primary ? Color.rgb(5, 18, 27) : white);
        b.setBackground(shape(primary ? cyan : panel2, 15, primary ? cyan : line));
        b.setPadding(dp(14), dp(9), dp(14), dp(9));
        return b;
    }

    private EditText editor(String hint, int minLines) {
        EditText e = new EditText(this);
        e.setTextSize(14);
        e.setTextColor(white);
        e.setHintTextColor(Color.rgb(104, 119, 145));
        e.setHint(hint);
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setMinLines(minLines);
        e.setPadding(dp(14), dp(13), dp(14), dp(13));
        e.setBackground(shape(Color.rgb(11, 16, 28), 15, line));
        return e;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private String brief() {
        String value = briefInput.getText().toString().trim();
        return value.isEmpty()
            ? "Chưa có mô tả dự án. Hãy hỏi người dùng để làm rõ mục tiêu, tính năng, thiết bị và giới hạn trước khi lập kế hoạch."
            : value;
    }

    private int stage() {
        return Math.max(0, stageSpinner.getSelectedItemPosition());
    }

    private String previousResults() {
        StringBuilder b = new StringBuilder();
        String[] labels = {"KẾ HOẠCH", "ĐẶC TẢ UI", "CODE / THIẾT KẾ KỸ THUẬT", "BÁO CÁO REVIEW", "KẾT QUẢ SỬA LỖI"};
        for (int i = 0; i < 5; i++) {
            String value = prefs.getString("result_" + i, "").trim();
            if (!value.isEmpty()) b.append("\\n--- ").append(labels[i]).append(" ---\\n").append(value).append("\\n");
        }
        return b.length() == 0 ? "Chưa có kết quả từ bước trước." : b.toString();
    }

    private String promptForStage() {
        String base = "Bạn đang tham gia một quy trình nhiều tác nhân AI để xây dựng ứng dụng Android.\\n"
            + "YÊU CẦU GỐC:\\n" + brief() + "\\n\\n"
            + "KẾT QUẢ CÁC BƯỚC TRƯỚC (hãy đọc và kế thừa, không làm mất yêu cầu):\\n"
            + previousResults() + "\\n\\n";
        switch (stage()) {
            case 0:
                return base + "VAI TRÒ: PROJECT MANAGER / LEAD ARCHITECT. Phân tích yêu cầu, xác định phạm vi MVP, kiến trúc, màn hình, dữ liệu, quyền Android, rủi ro và chia nhiệm vụ cho UI Designer, Android Developer, Reviewer. Đề xuất giải pháp miễn phí, ưu tiên Android native Java, minSdk 23. Đưa tiêu chí nghiệm thu.";
            case 1:
                return base + "VAI TRÒ: UI/UX DESIGNER. Thiết kế luồng màn hình, component, màu sắc, trạng thái loading/empty/error, thao tác một tay và khả năng tiếp cận. Đưa đặc tả đủ rõ để lập trình viên triển khai.";
            case 2:
                return base + "VAI TRÒ: SENIOR ANDROID DEVELOPER. Triển khai theo yêu cầu và đặc tả. Ưu tiên Java Android native, minSdk 23, tránh dependency không cần thiết và API key trả phí. Liệt kê file tạo/sửa, nội dung và cách kiểm thử. Không tuyên bố đã build nếu chưa chạy.";
            case 3:
                return base + "VAI TRÒ: INDEPENDENT CODE REVIEWER. Tìm lỗi compile, crash, lifecycle, quyền, bảo mật, mất dữ liệu, hiệu năng và tương thích. Xếp Critical/High/Medium/Low, nêu file, cách tái hiện và phương án sửa. Không bịa kết quả test.";
            case 4:
                return base + "VAI TRÒ: BUG FIX ENGINEER. Dựa trên review, sửa từng lỗi có căn cứ. Trả về patch hoặc nội dung file hoàn chỉnh, giữ tính năng đang hoạt động. Nếu thiếu log hoặc file, yêu cầu dữ liệu còn thiếu.";
            default:
                return base + "VAI TRÒ: RELEASE / BUILD ENGINEER. Kiểm tra Gradle, manifest, package, SDK, quyền, versioning, artifact và kiểm thử cài đặt. Đưa checklist GitHub Actions và cách xử lý log. Không tuyên bố build thành công nếu chưa có log thực tế.";
        }
    }

    private void copyPrompt() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("PyzAgent Agent Task", promptForStage()));
        toast("Đã sao chép nhiệm vụ. Đang mở " + models[modelSpinner.getSelectedItemPosition()] + "…");
    }

    private void openSelectedModel() {
        int index = modelSpinner.getSelectedItemPosition();
        copyPrompt();
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage(packages[index]);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(launch);
            } else startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(urls[index])));
        } catch (Exception e) {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(urls[index]))); }
            catch (Exception ignored) { toast("Không mở được ứng dụng hoặc trang web AI."); }
        }
    }

    private void saveProject() {
        prefs.edit().putString("brief", briefInput.getText().toString()).apply();
        toast("Đã lưu dự án trên điện thoại.");
    }

    private void saveResult() {
        int s = stage();
        prefs.edit().putString("brief", briefInput.getText().toString())
            .putString("result_" + s, resultInput.getText().toString()).apply();
        toast("Đã lưu kết quả công đoạn " + s + ".");
    }

    private void loadStageResult() {
        if (resultInput != null) resultInput.setText(prefs.getString("result_" + stage(), ""));
    }

    private void addSection(LinearLayout root, String number, String title) {
        LinearLayout row = horizontal();
        row.addView(tag(number, cyan));
        TextView t = label(title, 13, white, true);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.leftMargin = dp(10);
        row.addView(t, p);
        root.addView(row);
        gap(root, 10);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("freeai_workspace", MODE_PRIVATE);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(bg);
        LinearLayout root = vertical();
        root.setPadding(dp(18), dp(20), dp(18), dp(30));
        scroll.addView(root);

        LinearLayout top = horizontal();
        TextView logo = label("✦", 27, cyan, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(shape(Color.rgb(20, 47, 57), 14, Color.rgb(40, 105, 112)));
        top.addView(logo, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout brand = vertical();
        TextView name = label("PYZAGENT", 17, white, true);
        name.setLetterSpacing(0.16f);
        brand.addView(name);
        brand.addView(label("AGENT STUDIO  /  LOCAL FIRST", 9, muted, true));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, -2, 1);
        bp.leftMargin = dp(12);
        top.addView(brand, bp);
        top.addView(tag("BETA  •  0.4", violet));
        root.addView(top);
        gap(root, 24);

        TextView eyebrow = label("YOUR PRIVATE AI WORKSPACE", 10, cyan, true);
        eyebrow.setLetterSpacing(0.15f);
        root.addView(eyebrow);
        gap(root, 8);
        TextView headline = label("Build beyond\n imagination.", 32, white, true);
        headline.setLineSpacing(dp(1), 1.0f);
        root.addView(headline);
        gap(root, 8);
        TextView sub = label("Một không gian điều phối AI để biến ý tưởng thành sản phẩm Android.", 14, muted, false);
        sub.setLineSpacing(dp(3), 1.0f);
        root.addView(sub);
        gap(root, 17);

        LinearLayout status = horizontal();
        status.setPadding(dp(13), dp(11), dp(13), dp(11));
        status.setBackground(shape(Color.rgb(13, 35, 38), 14, Color.rgb(31, 83, 83)));
        TextView dot = label("●", 12, cyan, true);
        status.addView(dot);
        TextView statusText = label("  LOCAL-FIRST WORKSPACE     •     NO API KEY", 10, Color.rgb(156, 222, 218), true);
        status.addView(statusText);
        root.addView(status);
        gap(root, 20);

        LinearLayout stats = horizontal();
        String[][] metrics = {{"01","PROJECT"}, {"06","WORKFLOW STEPS"}, {"04","AI HANDOFFS"}};
        for (int i = 0; i < metrics.length; i++) {
            LinearLayout tile = vertical();
            tile.setPadding(dp(11), dp(12), dp(8), dp(12));
            tile.setBackground(shape(panel, 15, line));
            tile.addView(label(metrics[i][0], 20, i == 0 ? cyan : white, true));
            gap(tile, 3);
            tile.addView(label(metrics[i][1], 8, muted, true));
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) tp.leftMargin = dp(7);
            stats.addView(tile, tp);
        }
        root.addView(stats);
        gap(root, 23);

        addSection(root, "01", "PROJECT BRIEF");
        LinearLayout projectCard = card();
        projectCard.addView(label("What are we creating?", 15, white, true));
        gap(projectCard, 6);
        projectCard.addView(label("Mô tả mục tiêu, tính năng và trải nghiệm bạn muốn.", 12, muted, false));
        gap(projectCard, 12);
        briefInput = editor("Ví dụ: Tạo ứng dụng Android quản lý file có tìm kiếm, phân loại và giao diện hiện đại...", 4);
        briefInput.setText(prefs.getString("brief", ""));
        projectCard.addView(briefInput, new LinearLayout.LayoutParams(-1, -2));
        gap(projectCard, 10);
        Button saveBrief = actionButton("Lưu project brief", false);
        saveBrief.setOnClickListener(v -> saveProject());
        projectCard.addView(saveBrief);
        root.addView(projectCard);
        gap(root, 22);

        addSection(root, "02", "AGENT WORKFLOW");
        LinearLayout flow = card();
        flow.addView(label("Đội ngũ cộng tác", 15, white, true));
        gap(flow, 11);
        String[] roles = {"◈  Planner", "✧  UI / UX", "⌘  Developer", "✓  Reviewer", "⚡  Bug Fixer", "▣  Build Agent"};
        for (int i = 0; i < roles.length; i += 2) {
            LinearLayout r = horizontal();
            TextView a = tag(roles[i], i == 0 ? cyan : muted);
            r.addView(a, new LinearLayout.LayoutParams(0, -2, 1));
            TextView b = tag(roles[i + 1], violet);
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, -2, 1);
            rp.leftMargin = dp(8);
            r.addView(b, rp);
            flow.addView(r);
            if (i < roles.length - 2) gap(flow, 8);
        }
        gap(flow, 12);
        flow.addView(label("Các vai trò hiện được điều phối bằng quy trình prompt thủ công; local model và agent tự thao tác sẽ được tích hợp ở các bước tiếp theo.", 11, muted, false));
        root.addView(flow);
        gap(root, 22);

        addSection(root, "03", "SELECT TASK");
        LinearLayout taskCard = card();
        taskCard.addView(label("Bạn muốn agent thực hiện bước nào?", 14, white, true));
        gap(taskCard, 8);
        stageSpinner = new Spinner(this);
        ArrayAdapter<String> stageAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, stages);
        stageAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        stageSpinner.setAdapter(stageAdapter);
        stageSpinner.setSelection(prefs.getInt("stage", 0));
        taskCard.addView(stageSpinner, new LinearLayout.LayoutParams(-1, dp(50)));
        stageSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> p, View v, int position, long id) {
                prefs.edit().putInt("stage", position).apply();
                loadStageResult();
            }
            public void onNothingSelected(android.widget.AdapterView<?> p) { }
        });
        gap(taskCard, 10);
        taskCard.addView(label("AI PROVIDER", 9, muted, true));
        gap(taskCard, 4);
        modelSpinner = new Spinner(this);
        ArrayAdapter<String> modelAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, models);
        modelAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        modelSpinner.setAdapter(modelAdapter);
        taskCard.addView(modelSpinner, new LinearLayout.LayoutParams(-1, dp(48)));
        gap(taskCard, 10);
        Button launch = actionButton("✦   Generate task & open AI", true);
        launch.setOnClickListener(v -> openSelectedModel());
        taskCard.addView(launch);
        root.addView(taskCard);
        gap(root, 22);

        addSection(root, "04", "AGENT OUTPUT");
        LinearLayout outputCard = card();
        outputCard.addView(label("Work results", 15, white, true));
        gap(outputCard, 5);
        outputCard.addView(label("Lưu câu trả lời để giữ ngữ cảnh giữa các công đoạn.", 11, muted, false));
        gap(outputCard, 10);
        resultInput = editor("Dán kết quả AI vào đây...", 6);
        outputCard.addView(resultInput, new LinearLayout.LayoutParams(-1, -2));
        loadStageResult();
        gap(outputCard, 10);
        Button saveResult = actionButton("Lưu kết quả công đoạn", false);
        saveResult.setOnClickListener(v -> saveResult());
        outputCard.addView(saveResult);
        root.addView(outputCard);
        gap(root, 22);

        LinearLayout footer = vertical();
        footer.setGravity(Gravity.CENTER);
        footer.addView(label("PYZAGENT  •  BUILT FOR CREATORS", 9, muted, true));
        gap(footer, 5);
        footer.addView(label("Think locally. Build boldly.", 12, cyan, true));
        root.addView(footer);

        setContentView(scroll);
    }
}
