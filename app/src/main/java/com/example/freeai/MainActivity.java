package com.example.freeai;

import android.app.Activity;
import android.os.Bundle;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.*;

public class MainActivity extends Activity {
    private final int BG=Color.rgb(10,12,16), PANEL=Color.rgb(19,22,29), PANEL2=Color.rgb(27,31,40);
    private final int EDGE=Color.rgb(43,49,61), FG=Color.rgb(238,241,247), MUTED=Color.rgb(139,148,164);
    private final int ACCENT=Color.rgb(169,245,202), PURPLE=Color.rgb(183,164,255);
    private SharedPreferences prefs;
    private LinearLayout root, content, topBar;
    private EditText composer;
    private Spinner modelPicker;
    private TextView status;
    private String activeTab="Chat", mode="Code", attachedName="";
    private final String[] models={"ChatGPT","Gemini","Claude","DeepSeek"};
    private final String[] urls={"https://chatgpt.com/","https://gemini.google.com/","https://claude.ai/","https://chat.deepseek.com/"};
    private final String[] pkgs={"com.openai.chatgpt","com.google.android.apps.bard","com.anthropic.claude","com.deepseek.chat"};

    int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    GradientDrawable shape(int color,int radius,int stroke){
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius));
        if(stroke!=0)d.setStroke(dp(1),stroke); return d;
    }
    TextView text(String s,int size,int color,boolean bold){
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL)); return t;
    }
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    void space(LinearLayout p,int h){View v=new View(this);p.addView(v,new LinearLayout.LayoutParams(1,dp(h)));}
    LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h));}
    TextView pill(String s,int color){
        TextView t=text(s,11,color,true);t.setPadding(dp(11),dp(7),dp(11),dp(7));t.setBackground(shape(PANEL2,30,EDGE));return t;
    }
    Button button(String s,boolean primary){
        Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(13);b.setTypeface(null,Typeface.BOLD);
        b.setTextColor(primary?Color.rgb(12,24,18):FG);b.setBackground(shape(primary?ACCENT:PANEL2,14,primary?ACCENT:EDGE));
        b.setPadding(dp(12),dp(7),dp(12),dp(7));return b;
    }
    EditText edit(String hint,int lines){
        EditText e=new EditText(this);e.setTextColor(FG);e.setHintTextColor(MUTED);e.setHint(hint);e.setTextSize(14);
        e.setGravity(Gravity.TOP|Gravity.START);e.setMinLines(lines);e.setPadding(dp(14),dp(12),dp(14),dp(12));
        e.setBackground(shape(Color.rgb(13,16,22),16,EDGE));return e;
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override public void onCreate(Bundle b){super.onCreate(b);prefs=getSharedPreferences("pyzagent",MODE_PRIVATE);showApp();}
    void showApp(){
        root=col();root.setBackgroundColor(BG);
        root.setPadding(dp(16),dp(12),dp(16),dp(8));
        topBar=row();
        TextView mark=text("✳",25,ACCENT,true);mark.setGravity(Gravity.CENTER);mark.setBackground(shape(Color.rgb(29,48,39),13,Color.rgb(55,91,70)));
        topBar.addView(mark,lp(42,42));
        LinearLayout brand=col();TextView title=text("PyzAgent",18,FG,true);brand.addView(title);
        brand.addView(text("AI WORKSPACE",9,MUTED,true));
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-2,1);bp.leftMargin=dp(11);topBar.addView(brand,bp);
        TextView state=pill("● READY",ACCENT);topBar.addView(state);
        root.addView(topBar);space(root,16);
        content=col();ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(content);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        buildTab();
        LinearLayout nav=row();nav.setPadding(dp(3),dp(8),dp(3),dp(5));nav.setBackground(shape(PANEL,18,EDGE));
        String[] tabs={"Chat","Agents","Files","Models"};
        for(String tab:tabs){
            TextView item=text((activeTab.equals(tab)?"● ":"")+tab,12,activeTab.equals(tab)?ACCENT:MUTED,true);
            item.setGravity(Gravity.CENTER);item.setPadding(dp(3),dp(12),dp(3),dp(12));
            item.setOnClickListener(v->{activeTab=tab;showApp();});
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);nav.addView(item,p);
        }
        space(root,8);root.addView(nav);setContentView(root);
    }
    void heading(String title,String sub){
        content.addView(text(title,25,FG,true));space(content,5);
        content.addView(text(sub,12,MUTED,false));space(content,17);
    }
    LinearLayout panel(){
        LinearLayout p=col();p.setPadding(dp(14),dp(14),dp(14),dp(14));p.setBackground(shape(PANEL,18,EDGE));return p;
    }
    void buildTab(){
        if("Chat".equals(activeTab))buildChat();
        else if("Agents".equals(activeTab))buildAgents();
        else if("Files".equals(activeTab))buildFiles();
        else buildModels();
    }
    void buildChat(){
        heading("Chat", "Một nơi để trò chuyện, lập kế hoạch và làm việc với code.");
        LinearLayout chips=row();chips.addView(pill("PROJECT  "+prefs.getString("project","Untitled project"),ACCENT));
        content.addView(chips);space(content,14);
        LinearLayout modes=row();
        String[] ms={"Ask","Code","Plan"};
        for(String m:ms){TextView t=pill((mode.equals(m)?"✓ ":"")+m,mode.equals(m)?ACCENT:MUTED);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.rightMargin=dp(7);modes.addView(t,p);
            t.setOnClickListener(v->{mode=m;showApp();});}
        content.addView(modes);space(content,14);
        LinearLayout transcript=panel();
        transcript.addView(text("✳  PYZAGENT",11,ACCENT,true));space(transcript,9);
        transcript.addView(text("Mình có thể giúp bạn thiết kế ứng dụng, đọc cấu trúc dự án, lập kế hoạch code và chuẩn bị các thay đổi. Chọn model bên dưới để chuyển yêu cầu sang AI.",14,FG,false));
        space(transcript,13);
        String history=prefs.getString("chat_history","");
        if(!history.isEmpty()){
            TextView h=text(history,13,MUTED,false);h.setLineSpacing(dp(4),1f);transcript.addView(h);
        }
        content.addView(transcript);space(content,12);
        if(!attachedName.isEmpty()){content.addView(pill("📎  "+attachedName,ACCENT));space(content,8);}
        LinearLayout compose=panel();
        composer=edit("Nhắn tin cho PyzAgent… mô tả việc bạn muốn làm",4);
        compose.addView(composer,lp(-1,-2));space(compose,10);
        LinearLayout tools=row();
        Button attach=button("＋ File",false);attach.setOnClickListener(v->pickFile());tools.addView(attach);
        modelPicker=new Spinner(this);ArrayAdapter<String>a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,models);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);modelPicker.setAdapter(a);
        int selected=prefs.getInt("model",0);modelPicker.setSelection(selected);
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(0,dp(46),1);sp.leftMargin=dp(6);tools.addView(modelPicker,sp);
        Button send=button("Gửi  ↑",true);LinearLayout.LayoutParams sb=lp(-2,46);sb.leftMargin=dp(6);tools.addView(send,sb);
        send.setOnClickListener(v->sendToModel());
        compose.addView(tools);content.addView(compose);space(content,12);
        content.addView(text("MẸO",10,MUTED,true));space(content,6);
        content.addView(text("Code mode phù hợp yêu cầu lập trình. Plan mode dùng để phân tích và chia nhỏ công việc trước khi sửa dự án.",11,MUTED,false));
    }
    void buildAgents(){
        heading("Agent team","Các vai trò chuyên môn trong một quy trình coding.");
        String[][] agents={{"◈","Planner","Phân tích yêu cầu, kiến trúc và chia task."},{"✧","UI Designer","Luồng màn hình, component và trải nghiệm."},{"⌘","Developer","Triển khai code và thay đổi nhiều file."},{"✓","Reviewer","Kiểm tra lỗi, bảo mật và chất lượng code."},{"⚡","Bug Fixer","Phân tích log và đề xuất bản sửa."},{"▣","Build Agent","Gradle, GitHub Actions và APK."}};
        for(String[] ag:agents){LinearLayout p=panel();LinearLayout r=row();r.addView(text(ag[0],22,ACCENT,true));
            LinearLayout c=col();c.addView(text(ag[1],15,FG,true));c.addView(text(ag[2],11,MUTED,false));
            LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(0,-2,1);q.leftMargin=dp(12);r.addView(c,q);r.addView(pill("ROLE",PURPLE));p.addView(r);content.addView(p);space(content,9);}
        TextView note=text("Lưu ý: hiện đây là danh sách vai trò và prompt workflow. Chúng chưa phải sáu model độc lập chạy song song; cần tích hợp provider và runtime để thực thi tự động.",11,MUTED,false);
        content.addView(note);
    }
    void buildFiles(){
        heading("Workspace","Quản lý dự án và tệp đầu vào.");
        LinearLayout p=panel();p.addView(text("PROJECT",10,MUTED,true));space(p,6);
        EditText project=edit("Tên dự án",1);project.setText(prefs.getString("project","Untitled project"));p.addView(project);
        space(p,9);Button save=button("Lưu tên dự án",false);save.setOnClickListener(v->{prefs.edit().putString("project",project.getText().toString().trim()).apply();toast("Đã lưu");});p.addView(save);
        content.addView(p);space(content,12);
        LinearLayout f=panel();f.addView(text("TỆP ĐÍNH KÈM",15,FG,true));space(f,7);
        f.addView(text(attachedName.isEmpty()?"Chưa chọn tệp. Chọn tệp để đưa vào ngữ cảnh khi chuyển yêu cầu sang model.":attachedName,12,MUTED,false));
        space(f,10);Button pick=button("＋ Chọn tệp từ điện thoại",true);pick.setOnClickListener(v->pickFile());f.addView(pick);content.addView(f);space(content,12);
        content.addView(text("GitHub workspace, duyệt repository, diff và thao tác file trực tiếp sẽ được tích hợp theo từng phần; hiện chưa có kết nối repository trong app.",11,MUTED,false));
    }
    void buildModels(){
        heading("Model center","Chọn nhà cung cấp AI cho phiên làm việc.");
        LinearLayout p=panel();p.addView(text("MODEL HANDOFF",15,FG,true));space(p,6);
        p.addView(text("Các lựa chọn dưới đây mở dịch vụ tương ứng. Đây chưa phải kết nối API trực tiếp hoặc model local.",11,MUTED,false));space(p,12);
        for(int i=0;i<models.length;i++){final int ix=i;Button b=button(models[i]+"  ↗",false);b.setOnClickListener(v->{prefs.edit().putInt("model",ix).apply();openModel(ix,buildPrompt("Mở dịch vụ AI"));});p.addView(b);space(p,7);}
        content.addView(p);space(content,12);
        LinearLayout local=panel();local.addView(text("LOCAL MODEL",15,FG,true));space(local,6);
        local.addView(text("Chưa tích hợp engine GGUF/llama.cpp. Khi có runtime tương thích Android và kiểm thử RAM/ABI, mục này sẽ cho phép nhập model chạy offline, không cần API key.",12,MUTED,false));content.addView(local);
    }
    String buildPrompt(String user){
        String context="Bạn là trợ lý coding trong PyzAgent. Làm rõ yêu cầu, không bịa việc đã thực hiện. Ưu tiên Android Java minSdk 23. Khi đề xuất sửa code, nêu file, patch và cách kiểm thử.\nChế độ: "+mode+"\nDự án: "+prefs.getString("project","Untitled project")+"\n";
        if(!attachedName.isEmpty())context+="Tệp người dùng đã chọn: "+attachedName+" (hiện app mới ghi nhận tên tệp, chưa trích xuất nội dung).\n";
        if("Plan".equals(mode))context+="Lập kế hoạch theo từng bước, kiến trúc, rủi ro và tiêu chí nghiệm thu.\n";
        else if("Code".equals(mode))context+="Hãy đóng vai coding agent: phân tích, nêu file cần thay đổi, cung cấp patch đầy đủ và test.\n";
        return context+"YÊU CẦU NGƯỜI DÙNG:\n"+user;
    }
    void sendToModel(){
        String message=composer.getText().toString().trim();if(message.isEmpty()){toast("Nhập yêu cầu trước đã");return;}
        String history=prefs.getString("chat_history","");
        history+=(history.isEmpty()?"":"\n\n")+"YOU  ·  "+message;
        prefs.edit().putString("chat_history",history).apply();
        int index=modelPicker.getSelectedItemPosition();prefs.edit().putInt("model",index).apply();
        openModel(index,buildPrompt(message));
    }
    void openModel(int index,String prompt){
        ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("PyzAgent task",prompt));
        toast("Đã sao chép yêu cầu. Mở "+models[index]+" để tiếp tục.");
        try{Intent i=getPackageManager().getLaunchIntentForPackage(pkgs[index]);if(i!=null){startActivity(i);return;}}
        catch(Exception ignored){}
        try{startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(urls[index])));}catch(Exception e){toast("Không mở được dịch vụ AI");}
    }
    void pickFile(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");
        startActivityForResult(i,41);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==41&&result==RESULT_OK&&data!=null&&data.getData()!=null){
            Uri u=data.getData();getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            attachedName=u.getLastPathSegment();toast("Đã chọn tệp: "+attachedName);showApp();
        }
    }
}
