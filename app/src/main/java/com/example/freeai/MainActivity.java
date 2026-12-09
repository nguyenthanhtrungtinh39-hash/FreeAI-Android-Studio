package com.example.freeai;

import android.app.Activity;
import android.os.Bundle;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.Color;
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
    private EditText briefInput;
    private EditText resultInput;
    private Spinner stageSpinner;
    private Spinner modelSpinner;
    private SharedPreferences prefs;
    private final int ink = Color.rgb(25, 34, 53);
    private final int muted = Color.rgb(99, 111, 133);
    private final int accent = Color.rgb(83, 91, 235);

    private final String[] stages = {
        "0 · Lập kế hoạch",
        "1 · Thiết kế UI/UX",
        "2 · Lập trình Android",
        "3 · Kiểm tra code",
        "4 · Sửa lỗi theo review",
        "5 · Chuẩn bị build APK"
    };
    private final String[] models = {"ChatGPT", "Gemini", "Claude", "DeepSeek"};
    private final String[] packages = {
        "com.openai.chatgpt",
        "com.google.android.apps.bard",
        "com.anthropic.claude",
        "com.deepseek.chat"
    };
    private final String[] urls = {
        "https://chatgpt.com/",
        "https://gemini.google.com/",
        "https://claude.ai/",
        "https://chat.deepseek.com/"
    };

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
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        return b;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private String brief() {
        String value = briefInput.getText().toString().trim();
        return value.isEmpty() ? "Chưa có mô tả dự án. Hãy hỏi người dùng để làm rõ mục tiêu, tính năng, thiết bị và giới hạn trước khi lập kế hoạch." : value;
    }

    private int stage() {
        return Math.max(0, stageSpinner.getSelectedItemPosition());
    }

    private String previousResults() {
        StringBuilder b = new StringBuilder();
        String[] labels = {"KẾ HOẠCH", "ĐẶC TẢ UI", "CODE / THIẾT KẾ KỸ THUẬT", "BÁO CÁO REVIEW", "KẾT QUẢ SỬA LỖI"};
        for (int i = 0; i < 5; i++) {
            String value = prefs.getString("result_" + i, "").trim();
            if (!value.isEmpty()) {
                b.append("\n--- ").append(labels[i]).append(" ---\n");
                b.append(value).append("\n");
            }
        }
        return b.length() == 0 ? "Chưa có kết quả từ bước trước." : b.toString();
    }

    private String promptForStage() {
        String base = "Bạn đang tham gia một quy trình nhiều tác nhân AI để xây dựng ứng dụng Android.\n"
            + "YÊU CẦU GỐC:\n" + brief() + "\n\n"
            + "KẾT QUẢ CÁC BƯỚC TRƯỚC (hãy đọc và kế thừa, không làm mất yêu cầu):\n"
            + previousResults() + "\n\n";
        switch (stage()) {
            case 0:
                return base + "VAI TRÒ: PROJECT MANAGER / LEAD ARCHITECT. Phân tích yêu cầu, xác định phạm vi MVP, kiến trúc, màn hình, dữ liệu, quyền Android, rủi ro và chia nhiệm vụ tuần tự cho UI Designer, Android Developer, Reviewer. Đề xuất giải pháp miễn phí, ưu tiên Android native Java, minSdk 23, thao tác được trên điện thoại. Không bịa khả năng tích hợp AI/API. Trả về kế hoạch có tiêu chí nghiệm thu và các câu hỏi còn thiếu.";
            case 1:
                return base + "VAI TRÒ: UI/UX DESIGNER. Thiết kế luồng màn hình và giao diện Android cụ thể. Mô tả từng màn hình, thành phần, trạng thái loading/empty/error, màu sắc, khoảng cách, thao tác một tay và khả năng tiếp cận. Đưa đặc tả đủ rõ để lập trình viên triển khai. Giữ nguyên phạm vi đã thống nhất.";
            case 2:
                return base + "VAI TRÒ: SENIOR ANDROID DEVELOPER. Triển khai theo yêu cầu gốc, kế hoạch và đặc tả UI phía trên. Ưu tiên Java Android native, minSdk 23, không thêm dependency không cần thiết và không yêu cầu API key trả phí. Trả về danh sách file tạo/sửa cùng nội dung đầy đủ, hướng dẫn áp dụng chính xác và cách kiểm thử. Không tuyên bố đã commit hoặc build nếu chưa thực hiện.";
            case 3:
                return base + "VAI TRÒ: INDEPENDENT CODE REVIEWER. Phản biện độc lập toàn bộ thiết kế/code đã cung cấp. Tìm lỗi compile, crash, lifecycle, quyền Android, bảo mật, mất dữ liệu, hiệu năng và tương thích. Xếp mức Critical/High/Medium/Low, nêu file và đoạn liên quan, đưa cách tái hiện và phương án sửa. Không khen xã giao; không bịa đã chạy test.";
            case 4:
                return base + "VAI TRÒ: BUG FIX ENGINEER. Dựa trên review, sửa từng lỗi có căn cứ. Trả về patch hoặc nội dung file hoàn chỉnh, giữ tương thích dự án, không xóa tính năng đang hoạt động. Nếu thiếu log hoặc file, yêu cầu đúng dữ liệu còn thiếu thay vì đoán.";
            default:
                return base + "VAI TRÒ: RELEASE / BUILD ENGINEER. Chuẩn bị checklist build APK bằng GitHub Actions: kiểm tra Gradle, manifest, package, SDK, quyền, versioning, artifact và kiểm thử cài đặt. Đưa các bước cụ thể để chạy build, đọc log, xử lý lỗi. Không tuyên bố build thành công nếu chưa có log thực tế. GitHub Actions là công cụ build, không phải AI.";
        }
    }

    private void copyPrompt() {
        String prompt = promptForStage();
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("FreeAI Agent Task", prompt));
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
            } else {
                Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse(urls[index]));
                startActivity(web);
            }
        } catch (Exception e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(urls[index])));
            } catch (Exception ignored) {
                toast("Không mở được ứng dụng hoặc trang web AI.");
            }
        }
    }

    private void saveProject() {
        prefs.edit().putString("brief", briefInput.getText().toString()).apply();
        toast("Đã lưu mô tả dự án trên điện thoại.");
    }

    private void saveResult() {
        int s = stage();
        prefs.edit()
            .putString("brief", briefInput.getText().toString())
            .putString("result_" + s, resultInput.getText().toString())
            .apply();
        toast("Đã lưu kết quả bước " + s + ". Bước sau sẽ nhận được nội dung này.");
    }

    private void loadStageResult() {
        if (resultInput != null) resultInput.setText(prefs.getString("result_" + stage(), ""));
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

        root.addView(text("FREEAI  /  AGENT STUDIO", 12, accent, true));
        space(root, 8);
        root.addView(text("AI team điều phối dự án", 26, ink, true));
        space(root, 6);
        TextView intro = text("Một nhiệm vụ đi qua nhiều vai trò AI. Chọn model, mở ứng dụng, prompt được sao chép sẵn; sau khi AI trả lời, dán kết quả vào đây để chuyển ngữ cảnh cho agent tiếp theo.", 14, muted, false);
        intro.setLineSpacing(dp(3), 1.0f);
        root.addView(intro);
        space(root, 14);

        TextView status = text("●  4 MODEL HỖ TRỢ     •     KHÔNG CẦN API KEY", 11, Color.rgb(28, 137, 91), true);
        status.setPadding(dp(12), dp(10), dp(12), dp(10));
        status.setBackground(shape(Color.rgb(226, 246, 237), 12));
        root.addView(status);
        space(root, 22);

        root.addView(text("01  YÊU CẦU DỰ ÁN", 13, muted, true));
        space(root, 8);
        briefInput = new EditText(this);
        briefInput.setTextSize(14);
        briefInput.setTextColor(ink);
        briefInput.setHintTextColor(Color.rgb(150, 158, 174));
        briefInput.setHint("Mô tả app bạn muốn tạo, tính năng, giao diện và giới hạn...");
        briefInput.setGravity(Gravity.TOP | Gravity.START);
        briefInput.setMinLines(4);
        briefInput.setPadding(dp(14), dp(13), dp(14), dp(13));
        briefInput.setBackground(shape(Color.WHITE, 16));
        briefInput.setText(prefs.getString("brief", ""));
        root.addView(briefInput, new LinearLayout.LayoutParams(-1, -2));
        space(root, 8);
        Button saveBrief = button("Lưu yêu cầu dự án");
        saveBrief.setOnClickListener(v -> saveProject());
        root.addView(saveBrief);
        space(root, 22);

        root.addView(text("02  CHỌN CÔNG ĐOẠN", 13, muted, true));
        space(root, 8);
        stageSpinner = new Spinner(this);
        ArrayAdapter<String> stageAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, stages);
        stageAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        stageSpinner.setAdapter(stageAdapter);
        root.addView(stageSpinner, new LinearLayout.LayoutParams(-1, dp(52)));
        stageSpinner.setSelection(prefs.getInt("stage", 0));
        stageSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> p, View v, int position, long id) {
                prefs.edit().putInt("stage", position).apply();
                loadStageResult();
            }
            public void onNothingSelected(android.widget.AdapterView<?> p) { }
        });
        space(root, 16);

        root.addView(text("03  CHỌN MODEL AI", 13, muted, true));
        space(root, 8);
        modelSpinner = new Spinner(this);
        ArrayAdapter<String> modelAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, models);
        modelAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        modelSpinner.setAdapter(modelAdapter);
        root.addView(modelSpinner, new LinearLayout.LayoutParams(-1, dp(52)));
        space(root, 10);

        Button launch = button("Sao chép prompt + mở AI đã chọn");
        launch.setOnClickListener(v -> openSelectedModel());
        root.addView(launch);
        space(root, 22);

        root.addView(text("04  KẾT QUẢ TỪ AI", 13, muted, true));
        space(root, 8);
        TextView help = text("Sau khi AI trả lời: quay lại đây, dán toàn bộ kết quả vào ô dưới và lưu. Các công đoạn tiếp theo sẽ tự ghép những kết quả đã lưu vào prompt.", 13, muted, false);
        root.addView(help);
        space(root, 8);
        resultInput = new EditText(this);
        resultInput.setTextSize(13);
        resultInput.setTextColor(ink);
        resultInput.setHint("Dán kết quả AI vào đây...");
        resultInput.setGravity(Gravity.TOP | Gravity.START);
        resultInput.setMinLines(6);
        resultInput.setPadding(dp(14), dp(13), dp(14), dp(13));
        resultInput.setBackground(shape(Color.WHITE, 16));
        root.addView(resultInput, new LinearLayout.LayoutParams(-1, -2));
        loadStageResult();
        space(root, 8);
        Button saveResult = button("Lưu kết quả công đoạn này");
        saveResult.setOnClickListener(v -> saveResult());
        root.addView(saveResult);
        space(root, 18);

        TextView pipeline = text("LUỒNG LÀM VIỆC\nLập kế hoạch → UI/UX → Code → Review → Sửa lỗi → Build APK\n\nGitHub giữ mã nguồn. GitHub Actions biên dịch và lưu APK. Việc chuyển kết quả giữa các AI hiện cần người dùng xác nhận/dán; không có API key thì không thể tự động gọi model nền.", 12, muted, false);
        pipeline.setGravity(Gravity.CENTER);
        pipeline.setLineSpacing(dp(3), 1.0f);
        root.addView(pipeline);
        setContentView(scroll);
    }
}
