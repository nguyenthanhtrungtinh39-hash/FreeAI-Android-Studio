package com.example.freeai;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.Editable;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.database.Cursor;
import android.provider.OpenableColumns;

public class MainActivity extends Activity {
    private final int BG=Color.rgb(8,11,17), PANEL=Color.argb(218,25,32,44), PANEL2=Color.argb(225,35,45,59);
    private final int EDGE=Color.argb(150,116,139,164), FG=Color.rgb(241,246,252), MUTED=Color.rgb(157,171,190);
    private final int ACCENT=Color.rgb(166,244,214), PURPLE=Color.rgb(190,178,255);
    private SharedPreferences prefs;
    private LinearLayout root, content, topBar;
    private EditText composer;
    private TextView status;
    private final ExecutorService aiExecutor=Executors.newSingleThreadExecutor();
    private String activeTab="Chat", mode="Code", attachedName="";
    private String attachedText="";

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
        TextView t=text(s,11,color,true);t.setPadding(dp(11),dp(7),dp(11),dp(7));t.setBackground(shape(Color.argb(190,37,49,65),30,EDGE));return t;
    }
    Button button(String s,boolean primary){
        Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(13);b.setTypeface(null,Typeface.BOLD);
        b.setTextColor(primary?Color.rgb(12,24,18):FG);b.setBackground(shape(primary?ACCENT:PANEL2,18,primary?ACCENT:EDGE));b.setElevation(dp(primary?3:1));
        b.setPadding(dp(12),dp(7),dp(12),dp(7));return b;
    }
    EditText edit(String hint,int lines){
        EditText e=new EditText(this);e.setTextColor(FG);e.setHintTextColor(MUTED);e.setHint(hint);e.setTextSize(14);
        e.setGravity(Gravity.TOP|Gravity.START);e.setMinLines(lines);e.setPadding(dp(14),dp(12),dp(14),dp(12));
        e.setBackground(shape(Color.argb(190,12,19,29),21,EDGE));return e;
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override public void onCreate(Bundle b){super.onCreate(b);prefs=getSharedPreferences("pyzagent",MODE_PRIVATE);showApp();}
    void showApp(){
        root=col();
        root.setBackgroundColor(Color.rgb(18,18,18));
        root.setPadding(dp(14),dp(8),dp(14),dp(8));

        topBar=row();
        topBar.setPadding(dp(0),dp(5),dp(0),dp(10));
        TextView menu=text("☰",23,FG,false);
        menu.setGravity(Gravity.CENTER);
        menu.setBackground(shape(Color.rgb(38,38,38),14,Color.TRANSPARENT));
        topBar.addView(menu,lp(42,42));
        menu.setOnClickListener(v->showNavigationMenu());

        LinearLayout brand=col();
        brand.setPadding(dp(10),0,0,0);
        brand.addView(text("PyzAgent",17,FG,true));
        String providerStatus=!prefs.getString("remote_endpoint","").trim().isEmpty()
            ?"● API · "+prefs.getString("active_provider_name","Connected")
            :"○ Chưa kết nối AI";
        brand.addView(text(providerStatus,10,MUTED,false));
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-2,1);
        topBar.addView(brand,bp);

        TextView fresh=text("＋",27,FG,false);
        fresh.setGravity(Gravity.CENTER);
        fresh.setBackground(shape(Color.rgb(38,38,38),14,Color.TRANSPARENT));
        topBar.addView(fresh,lp(42,42));
        fresh.setOnClickListener(v->{
            prefs.edit().putString("chat_history","").putString("last_user_request","").apply();
            activeTab="Chat";showApp();
        });
        root.addView(topBar);

        content=col();
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(content);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        buildTab();
        setContentView(root);
    }
    void showNavigationMenu(){
        String[] items={"Chat mới","Chat","Agent team","Workspace & Files","Models & API"};
        new AlertDialog.Builder(this)
            .setTitle("PyzAgent")
            .setItems(items,(dialog,which)->{
                if(which==0){
                    prefs.edit().putString("chat_history","").putString("last_user_request","").apply();
                    activeTab="Chat";
                }else if(which==1)activeTab="Chat";
                else if(which==2)activeTab="Agents";
                else if(which==3)activeTab="Files";
                else activeTab="Models";
                showApp();
            }).show();
    }
    void heading(String title,String sub){
        content.addView(text(title,25,FG,true));space(content,5);
        content.addView(text(sub,12,MUTED,false));space(content,17);
    }
    LinearLayout panel(){
        LinearLayout p=col();p.setPadding(dp(14),dp(14),dp(14),dp(14));p.setBackground(shape(PANEL,24,EDGE));p.setElevation(dp(5));return p;
    }
    void buildTab(){
        if("Chat".equals(activeTab))buildChat();
        else if("Agents".equals(activeTab))buildAgents();
        else if("Files".equals(activeTab))buildFiles();
        else buildModels();
    }
    void buildChat(){
        String history=prefs.getString("chat_history","");
        if(history.trim().isEmpty()){
            LinearLayout welcome=col();
            welcome.setGravity(Gravity.CENTER);
            welcome.setPadding(dp(12),dp(42),dp(12),dp(20));
            ImageView avatar=new ImageView(this);
            avatar.setImageResource(R.drawable.pyz_launcher);
            avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
            welcome.addView(avatar,lp(62,62));
            space(welcome,18);
            welcome.addView(text("Chào bạn, mình là PyzAgent",23,FG,true));
            space(welcome,8);
            TextView subtitle=text("Bạn muốn làm gì hôm nay?",14,MUTED,false);
            subtitle.setGravity(Gravity.CENTER);
            welcome.addView(subtitle);
            space(welcome,24);

            String[][] prompts={
                {"✦  Giải thích một chủ đề","Giải thích cho tôi một chủ đề theo cách dễ hiểu."},
                {"⌘  Viết hoặc sửa code","Giúp tôi viết hoặc sửa code. Hãy hướng dẫn từng bước."},
                {"▤  Lên kế hoạch","Lập kế hoạch chi tiết cho dự án của tôi."}
            };
            for(String[] item:prompts){
                TextView suggestion=text(item[0],13,FG,true);
                suggestion.setPadding(dp(15),dp(14),dp(15),dp(14));
                suggestion.setBackground(shape(Color.rgb(38,38,38),16,Color.rgb(60,60,60)));
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
                p.bottomMargin=dp(9);
                welcome.addView(suggestion,p);
                suggestion.setOnClickListener(v->{composer.setText(item[1]);composer.setSelection(composer.length());});
            }
            content.addView(welcome,new LinearLayout.LayoutParams(-1,0,1));
        }else{
            content.setPadding(dp(3),dp(12),dp(3),dp(16));
            String[] blocks=history.split("\\n\\n(?=(?:YOU\\s*·|PYZAGENT\\s*·|=== PYZAGENT PIPELINE))");
            for(String block:blocks){
                if(block.trim().isEmpty())continue;
                boolean user=block.startsWith("YOU");
                LinearLayout message=row();
                message.setGravity(Gravity.TOP);
                if(user){
                    message.setGravity(Gravity.RIGHT|Gravity.TOP);
                    LinearLayout bubble=col();
                    bubble.setPadding(dp(15),dp(11),dp(15),dp(11));
                    bubble.setBackground(shape(Color.rgb(48,48,48),20,Color.TRANSPARENT));
                    TextView body=text(block.replaceFirst("^YOU\\s*·\\s*",""),15,FG,false);
                    body.setLineSpacing(dp(3),1f);
                    bubble.addView(body);
                    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);
                    p.width=Math.min(dp(310),getResources().getDisplayMetrics().widthPixels-dp(74));
                    p.bottomMargin=dp(18);
                    message.addView(bubble,p);
                }else{
                    ImageView avatar=new ImageView(this);
                    avatar.setImageResource(R.drawable.pyz_launcher);
                    avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    message.addView(avatar,lp(30,30));
                    LinearLayout answer=col();
                    answer.setPadding(dp(11),0,dp(4),dp(17));
                    String clean=block.replaceFirst("^PYZAGENT\\s*·\\s*(?:LOCAL|SELF-HOSTED)\\s*\\n?","");
                    TextView body=text(clean,15,FG,false);
                    body.setLineSpacing(dp(4),1.08f);
                    answer.addView(body);
                    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);
                    p.leftMargin=dp(8);
                    message.addView(answer,p);
                }
                LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,-2);
                mp.bottomMargin=dp(8);
                content.addView(message,mp);
            }
        }

        LinearLayout composerDock=col();
        composerDock.setPadding(0,dp(9),0,dp(3));
        LinearLayout compose=col();
        compose.setPadding(dp(13),dp(9),dp(9),dp(8));
        compose.setBackground(shape(Color.rgb(48,48,48),26,Color.rgb(72,72,72)));
        composer=edit("Nhắn tin cho PyzAgent",2);
        composer.setTextSize(15);
        composer.setBackgroundColor(Color.TRANSPARENT);
        composer.setPadding(dp(4),dp(5),dp(4),dp(7));
        compose.addView(composer,lp(-1,-2));

        LinearLayout tools=row();
        TextView attach=text("＋",25,Color.rgb(190,190,190),false);
        attach.setGravity(Gravity.CENTER);
        attach.setOnClickListener(v->pickFile());
        tools.addView(attach,lp(40,40));
        TextView modeChip=pill(mode+"  ▾",Color.rgb(210,210,210));
        modeChip.setBackground(shape(Color.rgb(58,58,58),18,Color.TRANSPARENT));
        modeChip.setOnClickListener(v->{
            String[] options={"Ask","Code","Plan"};
            new AlertDialog.Builder(this).setTitle("Chọn chế độ")
                .setItems(options,(dialog,which)->{mode=options[which];showApp();}).show();
        });
        LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(0,dp(38),1);
        mp.leftMargin=dp(5);tools.addView(modeChip,mp);
        TextView send=text("↑",23,Color.rgb(20,20,20),true);
        send.setGravity(Gravity.CENTER);
        send.setBackground(shape(Color.rgb(245,245,245),22,Color.TRANSPARENT));
        LinearLayout.LayoutParams sp=lp(42,42);sp.leftMargin=dp(7);
        tools.addView(send,sp);
        send.setOnClickListener(v->sendToModel());
        compose.addView(tools);
        composerDock.addView(compose);
        root.addView(composerDock);
    }
    void buildAgents(){
        heading("Agent team","Sáu vai trò tuần tự, có thể gán model server riêng trong Models.");
        content.addView(text("Pipeline lấy yêu cầu gần nhất trong Chat. Mỗi vai trò dùng server riêng nếu đã cấu hình; nếu không sẽ dùng backend mặc định.",12,MUTED,false));space(content,10);
        Button run=button("Chạy Agent Pipeline  ▶",true);
        run.setOnClickListener(v->runAgentPipeline());content.addView(run);space(content,14);
        String[][] agents={{"◈","Planner","Phân tích yêu cầu, kiến trúc và chia task."},{"✧","UI Designer","Luồng màn hình, component và trải nghiệm."},{"⌘","Developer","Triển khai code và thay đổi nhiều file."},{"✓","Reviewer","Kiểm tra lỗi, bảo mật và chất lượng code."},{"⚡","Bug Fixer","Phân tích log và đề xuất bản sửa."},{"▣","Build Agent","Gradle, GitHub Actions và APK."}};
        for(String[] ag:agents){LinearLayout p=panel();LinearLayout r=row();r.addView(text(ag[0],22,ACCENT,true));
            LinearLayout c=col();c.addView(text(ag[1],15,FG,true));c.addView(text(ag[2],11,MUTED,false));
            LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(0,-2,1);q.leftMargin=dp(12);r.addView(c,q);r.addView(pill("ROLE",PURPLE));p.addView(r);content.addView(p);space(content,9);}
        TextView note=text("Các vai trò chạy tuần tự theo dependency. Có thể định tuyến từng vai trò sang endpoint/model riêng ở Models; pipeline hiện chưa chạy song song và chưa tự ghi nhiều tệp hoặc chạy Gradle.",11,MUTED,false);
        content.addView(note);space(content,14);
        LinearLayout evolution=panel();evolution.addView(text("✦  PYZ EVOLUTION LAB",13,PURPLE,true));space(evolution,6);
        evolution.addView(text("Đánh giá cấu trúc workspace, tìm điểm yếu và tạo kế hoạch nâng cấp phiên bản có tiêu chí kiểm thử. Không tự ghi đè mã nguồn.",12,MUTED,false));space(evolution,10);
        Button evolve=button("Phân tích bản nâng cấp  ✧",true);evolve.setOnClickListener(v->runEvolutionReview());evolution.addView(evolve);content.addView(evolution);
    }

    void runEvolutionReview(){
        if(prefs.getString("remote_endpoint","").trim().isEmpty()&&!LocalLlmBridge.isLoaded()){toast("Chọn Google Gemini trong Models hoặc nạp GGUF offline.");return;}
        toast("Pyz Evolution đang rà soát workspace…");
        aiExecutor.execute(()->{
            try{
                WorkspaceFileManager manager=new WorkspaceFileManager(this);
                List<String> paths=manager.listFiles();
                StringBuilder inventory=new StringBuilder();
                inventory.append("Tên dự án: ").append(prefs.getString("project","Untitled project")).append("\n");
                inventory.append("Số tệp trong workspace: ").append(paths.size()).append("\n");
                int limit=Math.min(paths.size(),80);
                for(int i=0;i<limit;i++)inventory.append("- ").append(paths.get(i)).append("\n");
                if(paths.isEmpty())inventory.append("(Workspace chưa có tệp; chỉ có thể đánh giá kiến trúc ứng dụng hiện tại ở mức khái quát.)");
                String system="Bạn là Pyz Evolution Architect. Đánh giá trung thực, không tuyên bố đã sửa hoặc kiểm thử thứ chưa thực hiện. Tạo báo cáo tiếng Việt gồm: điểm mạnh, rủi ro, 5 cải tiến ưu tiên, đề xuất phiên bản kế tiếp, file dự kiến thay đổi, test bắt buộc, tiêu chí rollback. Ưu tiên offline, Android, bảo mật và không API key. Không đề xuất tự phát hành hoặc tự ghi đè mã nguồn.";
                String report=generateWithConfiguredBackend(system,
                    "Hãy đánh giá phiên bản PyzAgent hiện tại và đề xuất một vòng nâng cấp an toàn.\n"+inventory.toString());
                runOnUiThread(()->{
                    TextView body=text(report,13,FG,false);body.setPadding(dp(12),dp(10),dp(12),dp(10));body.setLineSpacing(dp(3),1f);
                    ScrollView scroll=new ScrollView(this);scroll.addView(body);
                    new AlertDialog.Builder(this).setTitle("Pyz Evolution · Báo cáo nâng cấp")
                        .setView(scroll).setPositiveButton("Đóng",null)
                        .setNeutralButton("Lưu báo cáo", (d,w)->{
                            try{manager.writeText(".pyzagent/evolution/latest.md",report);toast("Đã lưu báo cáo nâng cấp trong workspace");}
                            catch(Exception e){toast("Không lưu được báo cáo: "+e.getMessage());}
                        }).show();
                });
            }catch(Throwable e){runOnUiThread(()->toast("Evolution Lab lỗi: "+e.getMessage()));}
        });
    }

    // Each specialist token uses an isolated Android Keystore alias.
    String agentTokenId(AgentRole role){
        return "agent_"+role.name().toLowerCase(Locale.ROOT);
    }

    void runAgentPipeline(){
        String defaultEndpoint=prefs.getString("remote_endpoint","");
        String defaultModel=prefs.getString("remote_model","pyz");
        final ModelProvider provider;
        final Map<AgentRole,ModelProvider> roleOverrides=new EnumMap<>(AgentRole.class);
        try{
            String defaultToken=defaultEndpoint.isEmpty()?"":SecureTokenStore.read(this);
            provider=ModelProviderFactory.create(defaultEndpoint,defaultModel,defaultToken);
            for(AgentRole role:AgentRole.values()){
                String roleEndpoint=prefs.getString("agent_endpoint_"+role.name(),"").trim();
                if(roleEndpoint.isEmpty())continue;
                if(!roleEndpoint.startsWith("https://")){
                    toast("Endpoint của "+role.getTitle()+" phải dùng HTTPS");return;
                }
                String roleModel=prefs.getString("agent_model_"+role.name(),"").trim();
                if(roleModel.isEmpty())roleModel=defaultModel;
                String roleToken=SecureTokenStore.read(this,agentTokenId(role));
                roleOverrides.put(role,ModelProviderFactory.create(roleEndpoint,roleModel,roleToken));
            }
        }catch(Exception error){toast("Không đọc được cấu hình Agent: "+error.getMessage());return;}

        boolean hasLocalFallback=defaultEndpoint.isEmpty()
            && roleOverrides.size()<AgentRole.values().length;
        if(hasLocalFallback&&!LocalLlmBridge.isLoaded()){
            toast("Hãy kết nối Free AI API trong Models trước khi chạy Agent Pipeline; GGUF chỉ là tùy chọn offline.");return;
        }
        String brief=prefs.getString("last_user_request","");
        if(brief.trim().isEmpty()){toast("Hãy gửi yêu cầu đầu tiên trong Chat");return;}
        toast(roleOverrides.isEmpty()
            ?"Agent Pipeline đang chạy tuần tự trên backend mặc định…"
            :"Agent Pipeline đang định tuyến các vai trò tới model server riêng…");
        aiExecutor.execute(()->{
            try{
                AgentOrchestrator orchestrator=roleOverrides.isEmpty()
                    ?new AgentOrchestrator(provider)
                    :AgentOrchestrator.usingRouter(new AgentProviderRouter(provider,roleOverrides));
                AgentOrchestrator.RunResult result=orchestrator.run(
                    brief,Arrays.asList(AgentRole.values()),null,null
                );
                StringBuilder report=new StringBuilder();
                report.append("\n\n=== PYZAGENT PIPELINE · ").append(result.getRunId()).append(" ===");
                for(AgentOrchestrator.AgentOutput output:result.getOutputs()){
                    report.append("\n\n### ").append(output.getRole().getTitle()).append("\n")
                          .append(output.getContent());
                }
                String history=prefs.getString("chat_history","");
                String updated=history+report.toString();
                if(updated.length()>18000)updated=updated.substring(updated.length()-18000);
                prefs.edit().putString("chat_history",updated).apply();
                runOnUiThread(()->{activeTab="Chat";toast("Agent Pipeline đã hoàn tất");showApp();});
            }catch(Throwable e){
                runOnUiThread(()->toast("Agent Pipeline lỗi: "+e.getMessage()));
            }
        });
    }
    void buildFiles(){
        heading("Workspace","Nhập mã nguồn, xem và yêu cầu AI đề xuất sửa tệp.");
        LinearLayout project=panel();
        project.addView(text("PROJECT",10,MUTED,true));space(project,6);
        EditText name=edit("Tên dự án",1);name.setText(prefs.getString("project","Untitled project"));project.addView(name);
        space(project,8);
        Button saveName=button("Lưu tên dự án",false);
        saveName.setOnClickListener(v->{prefs.edit().putString("project",name.getText().toString().trim()).apply();toast("Đã lưu tên dự án");});
        project.addView(saveName);space(project,8);
        Button importZip=button("＋ Nhập project ZIP",true);importZip.setOnClickListener(v->pickProjectZip());project.addView(importZip);
        content.addView(project);space(content,12);
        LinearLayout files=panel();files.addView(text("TỆP TRONG WORKSPACE",15,FG,true));space(files,7);
        try{
            List<String> paths=new WorkspaceFileManager(this).listFiles();
            if(paths.isEmpty())files.addView(text("Chưa có mã nguồn. Nhập tệp ZIP của dự án để bắt đầu.",12,MUTED,false));
            for(String path:paths){
                Button item=button("▤  "+path,false);
                item.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
                item.setOnClickListener(v->openWorkspaceFile(path));
                files.addView(item);space(files,5);
            }
        }catch(Exception e){files.addView(text("Không đọc được workspace: "+e.getMessage(),12,MUTED,false));}
        content.addView(files);space(content,10);
        content.addView(text("ZIP được giải nén an toàn vào vùng riêng của ứng dụng. Chỉ các tệp mã nguồn/văn bản được nhập; tệp nhị phân bị bỏ qua. AI chỉ đề xuất nội dung thay thế, bạn xem trước và bấm Lưu mới ghi đè tệp.",11,MUTED,false));
    }
    void pickProjectZip(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");startActivityForResult(i,43);
    }
    void importProjectZip(Uri uri){
        toast("Đang nhập mã nguồn dự án…");
        aiExecutor.execute(()->{
            try{
                int count=ProjectZipImporter.importTextFiles(getContentResolver(),uri,new WorkspaceFileManager(this));
                runOnUiThread(()->{toast("Đã nhập "+count+" tệp mã nguồn");showApp();});
            }catch(Exception e){runOnUiThread(()->toast("Nhập ZIP lỗi: "+e.getMessage()));}
        });
    }
    void openWorkspaceFile(String path){
        try{
            String source=new WorkspaceFileManager(this).readText(path);
            EditText editor=edit("Nội dung tệp",12);editor.setText(source);editor.setMinLines(12);
            ScrollView scroll=new ScrollView(this);scroll.addView(editor);
            AlertDialog dialog=new AlertDialog.Builder(this).setTitle(path).setView(scroll)
                .setPositiveButton("Lưu",null).setNegativeButton("Đóng",null)
                .setNeutralButton("AI đề xuất sửa",null).create();
            dialog.setOnShowListener(v->{
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w->{
                    try{
                        WorkspaceFileManager manager=new WorkspaceFileManager(this);
                        manager.writeText(".pyzagent-backups/"+path.replace("/","__")+".bak",source);
                        manager.writeText(path,editor.getText().toString());
                        dialog.dismiss();toast("Đã lưu tệp và tạo bản sao lưu");showApp();
                    }catch(Exception e){toast("Lưu tệp lỗi: "+e.getMessage());}
                });
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(w->{
                    String current=editor.getText().toString();dialog.dismiss();showAiEditDialog(path,current);
                });
            });
            dialog.show();
        }catch(Exception e){toast("Không mở được tệp: "+e.getMessage());}
    }
    void showAiEditDialog(String path,String source){
        if(prefs.getString("remote_endpoint","").trim().isEmpty()&&!LocalLlmBridge.isLoaded()){toast("Hãy kết nối Free AI API trong Models trước; GGUF chỉ là tùy chọn offline.");return;}
        if(source.length()>24000){toast("Tệp quá dài cho một lần sửa. Hãy chọn tệp nhỏ hơn.");return;}
        EditText request=edit("Mô tả thay đổi muốn AI thực hiện",4);
        new AlertDialog.Builder(this).setTitle("Yêu cầu AI sửa: "+path).setMessage("AI sẽ tạo bản đề xuất. Tệp gốc không bị thay đổi cho đến khi bạn xác nhận lưu.")
            .setView(request).setNegativeButton("Hủy",null)
            .setPositiveButton("Tạo đề xuất", (d,w)->{
                String instruction=request.getText().toString().trim();
                if(instruction.isEmpty()){toast("Hãy mô tả thay đổi");return;}
                toast("AI đang phân tích và tạo bản sửa…");
                aiExecutor.execute(()->{
                    try{
                        String system="Bạn là kỹ sư phần mềm. Trả về TOÀN BỘ nội dung tệp đã sửa, không dùng markdown fence, không giải thích bên ngoài. Giữ nguyên các phần không liên quan. Nếu thiếu thông tin, không tự bịa API.";
                        String prompt="Đường dẫn: "+path+"\nYÊU CẦU SỬA:\n"+instruction+"\n\nNỘI DUNG TỆP HIỆN TẠI:\n"+source;
                        String proposal=stripCodeFence(generateWithConfiguredBackend(system,prompt));
                        runOnUiThread(()->showPatchPreview(path,source,proposal));
                    }catch(Throwable e){runOnUiThread(()->toast("AI sửa tệp lỗi: "+e.getMessage()));}
                });
            }).show();
    }
    String stripCodeFence(String value){
        if(value==null)return "";
        String out=value.trim();
        if(out.startsWith("```")){
            int first=out.indexOf('\n');if(first>=0)out=out.substring(first+1);
            int last=out.lastIndexOf("```");if(last>=0)out=out.substring(0,last);
        }
        return out.trim();
    }
    void showPatchPreview(String path,String original,String proposal){
        EditText preview=edit("Bản sửa do AI đề xuất",14);preview.setText(proposal);preview.setMinLines(14);
        ScrollView scroll=new ScrollView(this);scroll.addView(preview);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Xem trước bản sửa")
            .setMessage("Kiểm tra nội dung trước khi lưu. Bản gốc sẽ được sao lưu.")
            .setView(scroll).setPositiveButton("Lưu bản sửa",null).setNegativeButton("Hủy",null).create();
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w->{
            try{
                WorkspaceFileManager manager=new WorkspaceFileManager(this);
                manager.writeText(".pyzagent-backups/"+path.replace("/","__")+".bak",original);
                manager.writeText(path,preview.getText().toString());
                dialog.dismiss();toast("Đã lưu bản sửa và giữ bản sao lưu");showApp();
            }catch(Exception e){toast("Không lưu được: "+e.getMessage());}
        }));
        dialog.show();
    }
    void showFreeProviderCatalog(){
        try{
            org.json.JSONArray providers=ProviderCatalog.loadOpenAiCompatible(this);
            ArrayList<String> labels=new ArrayList<>();
            Map<String,org.json.JSONObject> byLabel=new LinkedHashMap<>();
            for(int i=0;i<providers.length();i++){
                org.json.JSONObject item=providers.getJSONObject(i);
                String name=item.optString("name","Unnamed provider");
                String tier=item.optString("tier","free");
                String suffix=item.optBoolean("card")?" · cần thẻ":(item.optBoolean("phone")?" · cần xác minh điện thoại":" · không cần thẻ");
                String label=name+" · "+tier+suffix;
                labels.add(label);byLabel.put(label,item);
            }
            LinearLayout layout=col();
            EditText search=edit("Tìm nhà cung cấp...",1);
            search.setSingleLine(true);layout.addView(search);
            ListView list=new ListView(this);
            ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,labels);
            list.setAdapter(adapter);
            layout.addView(list,new LinearLayout.LayoutParams(-1,dp(390)));
            AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Free AI API · "+labels.size()+" nhà cung cấp")
                .setView(layout).setNegativeButton("Đóng",null).create();
            list.setOnItemClickListener((parent,view,position,id)->{
                String label=adapter.getItem(position);
                org.json.JSONObject selected=byLabel.get(label);
                dialog.dismiss();
                if(selected!=null)showProviderSetup(selected);
            });
            search.addTextChangedListener(new TextWatcher(){
                @Override public void beforeTextChanged(CharSequence value,int start,int count,int after){}
                @Override public void onTextChanged(CharSequence value,int start,int before,int count){adapter.getFilter().filter(value);}
                @Override public void afterTextChanged(Editable value){}
            });
            dialog.show();
        }catch(Exception error){toast("Không tải được danh mục provider: "+error.getMessage());}
    }

    void showProviderSetup(org.json.JSONObject provider){
        String name=provider.optString("name","AI Provider");
        String base=provider.optString("base_url","");
        String endpoint=base.replaceAll("/+$","")+"/chat/completions";
        String providerId=provider.optString("id","provider");
        String detailsUrl="https://github.com/RitOnchain/awesome-free-ai-apis/blob/main/providers/"+providerId+".md";
        LinearLayout fields=col();
        fields.addView(text("Miễn phí: "+provider.optString("tier","unknown")+" · Cập nhật dữ liệu: "+provider.optString("verified","không rõ"),11,ACCENT,false));space(fields,5);
        fields.addView(text("Giới hạn: "+provider.optString("rate_limit","Không công bố")+"\nQuota: "+provider.optString("quota","Không công bố")+"\nĐăng ký: "+provider.optString("signup","Kiểm tra trang nhà cung cấp"),11,MUTED,false));space(fields,8);
        EditText endpointInput=edit("HTTPS endpoint /v1/chat/completions",2);
        endpointInput.setText(endpoint);fields.addView(endpointInput);space(fields,6);
        EditText modelInput=edit("Model ID (xem trang hướng dẫn provider)",1);
        fields.addView(modelInput);space(fields,6);
        EditText keyInput=edit("API key của chính bạn (có thể để trống nếu provider cho phép)",1);
        keyInput.setSingleLine(true);
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        fields.addView(keyInput);space(fields,5);
        fields.addView(text("Model ID không được liệt kê trong snapshot tổng hợp; hãy xem hướng dẫn provider. Endpoint có {account_id} hoặc placeholder phải được thay bằng thông tin tài khoản của bạn. Không nhập API key vào nơi công khai.",10,MUTED,false));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Kết nối "+name).setView(fields)
            .setNegativeButton("Hủy",null)
            .setNeutralButton("Mở trang đăng ký",(d,w)->{
                String url=provider.optString("key_url",provider.optString("website",""));
                if(url.startsWith("https://"))try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){toast("Không mở được trang provider");}
            })
            .setPositiveButton("Lưu và dùng",null).create();
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w->{
            String chosenEndpoint=endpointInput.getText().toString().trim();
            String model=modelInput.getText().toString().trim();
            String key=keyInput.getText().toString().trim();
            if(!chosenEndpoint.startsWith("https://")){toast("Endpoint phải dùng HTTPS");return;}
            if(chosenEndpoint.contains("{")||chosenEndpoint.contains("}")){toast("Hãy thay placeholder trong endpoint bằng thông tin tài khoản của bạn");return;}
            if(model.isEmpty()){toast("Nhập Model ID theo tài liệu provider");return;}
            try{
                if(!key.isEmpty())SecureTokenStore.save(this,key);
                else SecureTokenStore.clear(this);
                prefs.edit().putString("remote_endpoint",chosenEndpoint)
                    .putString("remote_model",model)
                    .putString("active_provider_name",name)
                    .putString("active_provider_id",providerId).apply();
                dialog.dismiss();
                toast("Đã cấu hình "+name+"; hãy kiểm tra kết nối trong phần server");
                showApp();
            }catch(Exception error){toast("Không lưu được cấu hình an toàn: "+error.getMessage());}
        }));
        dialog.show();
    }

    void buildModels(){
        heading("AI Providers & Runtime","Mặc định dùng Free AI API. GGUF chỉ là tùy chọn chạy offline.");
        LinearLayout gemini=panel();
        gemini.addView(text("GOOGLE GEMINI · MẶC ĐỊNH",15,FG,true));space(gemini,6);
        gemini.addView(text("Dùng đúng Gemini generateContent API. API key được lưu mã hóa bằng Android Keystore; không nhúng vào mã nguồn hoặc APK.",11,MUTED,false));space(gemini,8);
        EditText geminiKey=edit("Dán API key mới từ Google AI Studio",1);
        geminiKey.setSingleLine(true);
        geminiKey.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        gemini.addView(geminiKey);space(gemini,7);
        String currentEndpoint=prefs.getString("remote_endpoint","");
        gemini.addView(text(currentEndpoint.contains("generativelanguage.googleapis.com")
            ?"Gemini đang được chọn làm backend mặc định."
            :"Gemini chưa được chọn làm backend mặc định.",11,MUTED,false));space(gemini,8);
        Button useGemini=button("Lưu key và dùng Gemini mặc định",true);
        useGemini.setOnClickListener(v->{
            String key=geminiKey.getText().toString().trim();
            if(key.isEmpty()){toast("Nhập API key Gemini mới trước khi lưu");return;}
            try{
                SecureTokenStore.save(this,key);
                prefs.edit()
                    .putString("remote_endpoint","https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-latest:generateContent")
                    .putString("remote_model","gemini-flash-latest")
                    .putString("active_provider_name","Google Gemini").apply();
                toast("Đã chọn Gemini làm AI mặc định");
                showApp();
            }catch(Exception error){toast("Không lưu được API key: "+error.getMessage());}
        });
        gemini.addView(useGemini);
        content.addView(gemini);space(content,12);

        LinearLayout hub=panel();
        hub.addView(text("FREE AI API HUB",15,FG,true));space(hub,6);
        hub.addView(text("Danh mục 83 nhà cung cấp có API tương thích OpenAI, trích xuất từ awesome-free-ai-apis. Bạn tự đăng ký và nhập API key của chính mình; token được mã hóa bằng Android Keystore.",11,MUTED,false));space(hub,9);
        Button browseProviders=button("Khám phá nhà cung cấp API miễn phí",true);
        browseProviders.setOnClickListener(v->showFreeProviderCatalog());
        hub.addView(browseProviders);
        content.addView(hub);space(content,12);
        LinearLayout p=panel();p.addView(text("MODEL GGUF · OFFLINE",15,FG,true));space(p,7);
        String path=prefs.getString("local_model_path","");
        File current=path.isEmpty()?null:new File(path);
        boolean available=current!=null&&current.isFile();
        p.addView(text(available?"Đã nhập: "+current.getName():"Chưa có model GGUF.",12,available?ACCENT:MUTED,false));
        space(p,10);
        Button choose=button("＋ Nhập model GGUF",true);choose.setOnClickListener(v->pickModel());p.addView(choose);space(p,8);
        Button load=button("Nạp model vào bộ nhớ",false);load.setEnabled(available);
        load.setOnClickListener(v->loadLocalModel(path));p.addView(load);space(p,8);
        Button unload=button("Giải phóng bộ nhớ model",false);
        unload.setOnClickListener(v->aiExecutor.execute(()->{
            try{LocalLlmBridge.unload();runOnUiThread(()->toast("Đã giải phóng bộ nhớ model"));}
            catch(Exception e){runOnUiThread(()->toast("Không thể giải phóng: "+e.getMessage()));}
        }));p.addView(unload);content.addView(p);space(content,12);

        LinearLayout info=panel();info.addView(text("VÌ SAO GGUF CHẬM?",14,FG,true));space(info,6);
        info.addView(text("Runtime hiện tại chạy CPU-only, 2 luồng, context 1024 và GPU layers 0. Model lớn hoặc RAM trống thấp sẽ làm tốc độ giảm và máy nóng. Model nhỏ 0.5B–1.5B Q4 giảm tải nhưng không biến điện thoại thành máy chủ AI mạnh.",12,MUTED,false));
        content.addView(info);space(content,12);

        LinearLayout remote=panel();
        remote.addView(text("PYZ SELF-HOSTED SERVER",15,FG,true));space(remote,6);
        remote.addView(text("Chuyển suy luận sang máy chủ do bạn kiểm soát. Máy chủ cần API tương thích OpenAI Chat Completions qua HTTPS. Không cần API key nhà cung cấp AI; máy chủ vẫn cần GPU/CPU và chi phí vận hành.",11,MUTED,false));space(remote,9);
        EditText endpointInput=edit("https://server-cua-ban/v1/chat/completions",2);
        endpointInput.setText(prefs.getString("remote_endpoint",""));remote.addView(endpointInput);space(remote,7);
        EditText modelInput=edit("Tên model trên server",1);
        modelInput.setText(prefs.getString("remote_model","pyz"));remote.addView(modelInput);space(remote,8);
        EditText tokenInput=edit("Bearer token của máy chủ (không phải API key AI)",1);
        tokenInput.setSingleLine(true);
        tokenInput.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        remote.addView(tokenInput);space(remote,5);
        remote.addView(text("Token được mã hóa bằng Android Keystore trên thiết bị. Để trống nếu muốn giữ token đã lưu.",10,MUTED,false));space(remote,8);
        Button saveRemote=button("Lưu cấu hình server và token",true);
        saveRemote.setOnClickListener(v->{
            String endpoint=endpointInput.getText().toString().trim();
            String modelName=modelInput.getText().toString().trim();
            String token=tokenInput.getText().toString().trim();
            if(!endpoint.isEmpty()&&!endpoint.startsWith("https://")){toast("Endpoint phải dùng HTTPS");return;}
            try{
                if(!token.isEmpty())SecureTokenStore.save(this,token);
                prefs.edit().putString("remote_endpoint",endpoint).putString("remote_model",modelName).apply();
                toast(endpoint.isEmpty()?"Đã tắt server, quay về GGUF local":"Đã lưu cấu hình PYZ server");showApp();
            }catch(Exception error){toast("Không lưu được token an toàn: "+error.getMessage());}
        });
        remote.addView(saveRemote);space(remote,7);
        Button clearToken=button("Xóa token đã lưu",false);
        clearToken.setOnClickListener(v->{
            try{SecureTokenStore.clear(this);tokenInput.setText("");toast("Đã xóa token máy chủ");}
            catch(Exception error){toast("Không xóa được token: "+error.getMessage());}
        });
        remote.addView(clearToken);space(remote,7);
        Button testRemote=button("Kiểm tra kết nối và model",false);
        testRemote.setOnClickListener(v->{
            String endpoint=endpointInput.getText().toString().trim();
            String modelName=modelInput.getText().toString().trim();
            String token=tokenInput.getText().toString().trim();
            if(endpoint.isEmpty()||!endpoint.startsWith("https://")){
                toast("Nhập endpoint HTTPS trước khi kiểm tra");return;
            }
            ModelProvider testProvider;
            try{
                if(!token.isEmpty())SecureTokenStore.save(this,token);
                testProvider=ModelProviderFactory.create(endpoint,modelName,SecureTokenStore.read(this));
            }catch(Exception error){toast("Không đọc được token/cấu hình: "+error.getMessage());return;}
            testRemote.setEnabled(false);
            toast("Đang gửi yêu cầu kiểm tra tới server…");
            aiExecutor.execute(()->{
                try{
                    String answer=testProvider.generate(
                        "Bạn là máy chủ kiểm tra PYZ. Trả lời ngắn gọn, đúng yêu cầu người dùng.",
                        Collections.singletonList(new ChatTurn(ChatTurn.Role.USER,
                            "Hãy trả lời đúng một câu: PYZ server OK.")),null);
                    String preview=answer.length()>90?answer.substring(0,90):answer;
                    runOnUiThread(()->{testRemote.setEnabled(true);toast("Kết nối thành công: "+preview);});
                }catch(Throwable error){
                    String message=error.getMessage()==null?error.getClass().getSimpleName():error.getMessage();
                    runOnUiThread(()->{testRemote.setEnabled(true);toast("Kiểm tra thất bại: "+message);});
                }
            });
        });
        remote.addView(testRemote);space(remote,7);
        remote.addView(text(prefs.getString("remote_endpoint","").isEmpty()?"Chế độ hiện tại: GGUF local":"Chế độ hiện tại: PYZ self-hosted",11,ACCENT,false));
        content.addView(remote);space(content,12);

        LinearLayout routing=panel();
        routing.addView(text("AGENT MODEL ROUTING",15,FG,true));space(routing,6);
        routing.addView(text("Có thể gán từng vai trò cho server HTTPS/model riêng. Endpoint để trống sẽ dùng backend mặc định ở trên. Các token riêng được mã hóa bằng Android Keystore.",11,MUTED,false));space(routing,9);
        Map<AgentRole,EditText[]> routeFields=new EnumMap<>(AgentRole.class);
        for(AgentRole role:AgentRole.values()){
            routing.addView(text(role.getTitle().toUpperCase(Locale.ROOT),12,ACCENT,true));space(routing,5);
            EditText roleEndpoint=edit("Endpoint HTTPS riêng (để trống = backend mặc định)",2);
            roleEndpoint.setText(prefs.getString("agent_endpoint_"+role.name(),""));
            routing.addView(roleEndpoint);space(routing,5);
            EditText roleModel=edit("Model alias (để trống = model mặc định)",1);
            roleModel.setText(prefs.getString("agent_model_"+role.name(),""));
            routing.addView(roleModel);space(routing,5);
            EditText roleToken=edit("Bearer token riêng (để trống = giữ token đã lưu)",1);
            roleToken.setSingleLine(true);
            roleToken.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
            routing.addView(roleToken);space(routing,5);
            Button testRole=button("Kiểm tra server của "+role.getTitle(),false);
            testRole.setOnClickListener(v->{
                String testEndpoint=roleEndpoint.getText().toString().trim();
                String testModel=roleModel.getText().toString().trim();
                String enteredToken=roleToken.getText().toString().trim();
                if(testEndpoint.isEmpty()||!testEndpoint.startsWith("https://")){
                    toast("Nhập endpoint HTTPS cho "+role.getTitle());return;
                }
                try{
                    if(testModel.isEmpty())testModel=prefs.getString("remote_model","pyz");
                    String testToken=enteredToken.isEmpty()
                        ?SecureTokenStore.read(this,agentTokenId(role)):enteredToken;
                    ModelProvider testProvider=ModelProviderFactory.create(testEndpoint,testModel,testToken);
                    testRole.setEnabled(false);
                    testRole.setText("Đang kiểm tra...");
                    aiExecutor.execute(()->{
                        try{
                            String answer=testProvider.generate(
                                "You are a PYZ endpoint connectivity check. Reply briefly to the user.",
                                Collections.singletonList(new ChatTurn(ChatTurn.Role.USER,
                                    "Reply with exactly: PYZ ROLE OK.")),null);
                            String preview=answer.length()>70?answer.substring(0,70):answer;
                            runOnUiThread(()->{
                                testRole.setEnabled(true);
                                testRole.setText("Kiểm tra server của "+role.getTitle());
                                toast(role.getTitle()+" kết nối OK: "+preview);
                            });
                        }catch(Throwable error){
                            String message=error.getMessage()==null?error.getClass().getSimpleName():error.getMessage();
                            runOnUiThread(()->{
                                testRole.setEnabled(true);
                                testRole.setText("Kiểm tra server của "+role.getTitle());
                                toast(role.getTitle()+" lỗi: "+message);
                            });
                        }
                    });
                }catch(Exception error){toast("Không kiểm tra được token: "+error.getMessage());}
            });
            routing.addView(testRole);space(routing,5);
            Button clearRoleToken=button("Xóa token riêng của vai trò này",false);
            clearRoleToken.setOnClickListener(v->{
                try{SecureTokenStore.clear(this,agentTokenId(role));roleToken.setText("");toast("Đã xóa token "+role.getTitle());}
                catch(Exception error){toast("Không xóa được token: "+error.getMessage());}
            });
            routing.addView(clearRoleToken);space(routing,10);
            routeFields.put(role,new EditText[]{roleEndpoint,roleModel,roleToken});
        }
        Button saveRouting=button("Lưu định tuyến Agent",true);
        saveRouting.setOnClickListener(v->{
            android.content.SharedPreferences.Editor editor=prefs.edit();
            for(Map.Entry<AgentRole,EditText[]> entry:routeFields.entrySet()){
                AgentRole role=entry.getKey();
                EditText[] fields=entry.getValue();
                String roleEndpoint=fields[0].getText().toString().trim();
                if(!roleEndpoint.isEmpty()&&!roleEndpoint.startsWith("https://")){
                    toast("Endpoint của "+role.getTitle()+" phải dùng HTTPS");return;
                }
            }
            try{
                for(Map.Entry<AgentRole,EditText[]> entry:routeFields.entrySet()){
                    AgentRole role=entry.getKey();
                    EditText[] fields=entry.getValue();
                    String roleEndpoint=fields[0].getText().toString().trim();
                    String roleModel=fields[1].getText().toString().trim();
                    String roleToken=fields[2].getText().toString().trim();
                    editor.putString("agent_endpoint_"+role.name(),roleEndpoint);
                    editor.putString("agent_model_"+role.name(),roleModel);
                    if(!roleToken.isEmpty())SecureTokenStore.save(this,agentTokenId(role),roleToken);
                }
                editor.apply();toast("Đã lưu định tuyến cho các Agent");
            }catch(Exception error){toast("Không lưu được định tuyến: "+error.getMessage());}
        });
        routing.addView(saveRouting);
        content.addView(routing);space(content,12);
        content.addView(text("Khi dùng server, câu hỏi và ngữ cảnh sẽ được gửi tới endpoint bạn nhập. Chỉ cấu hình máy chủ bạn sở hữu hoặc tin cậy. Để trống endpoint để dùng GGUF offline.",11,MUTED,false));
    }
    void pickModel(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");startActivityForResult(i,42);
    }
    String getDisplayName(Uri uri){
        Cursor c=null;
        try{c=getContentResolver().query(uri,null,null,null,null);if(c!=null&&c.moveToFirst()){
            int ix=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(ix>=0)return c.getString(ix);
        }}catch(Exception ignored){}finally{if(c!=null)c.close();}
        String last=uri.getLastPathSegment();return last==null?"model.gguf":last;
    }
    void importModel(Uri uri){
        String name=getDisplayName(uri);
        if(!name.toLowerCase(Locale.ROOT).endsWith(".gguf")){toast("Chỉ hỗ trợ tệp .gguf");return;}
        toast("Đang nhập model, vui lòng chờ…");
        aiExecutor.execute(()->{
            try{
                File dir=getExternalFilesDir("models");if(dir==null)dir=new File(getFilesDir(),"models");
                if(!dir.exists()&&!dir.mkdirs())throw new IOException("Không tạo được thư mục model");
                String safe=name.replaceAll("[^A-Za-z0-9._-]","_");File target=new File(dir,safe);
                try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new BufferedOutputStream(new FileOutputStream(target))){
                    if(in==null)throw new IOException("Không đọc được tệp đã chọn");
                    byte[] buffer=new byte[1024*1024];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
                }
                prefs.edit().putString("local_model_path",target.getAbsolutePath()).apply();
                runOnUiThread(()->{toast("Đã nhập model: "+safe);showApp();});
            }catch(Exception e){runOnUiThread(()->toast("Nhập model lỗi: "+e.getMessage()));}
        });
    }
    void loadLocalModel(String path){
        toast("Đang nạp model vào RAM…");
        aiExecutor.execute(()->{
            try{LocalLlmBridge.loadModel(path);runOnUiThread(()->{toast("Model đã sẵn sàng chạy offline");showApp();});}
            catch(Throwable e){runOnUiThread(()->toast("Nạp model thất bại: "+e.getMessage()));}
        });
    }
    /** Uses the configured remote API first; local GGUF is only an explicit offline fallback. */
    String generateWithConfiguredBackend(String systemPrompt,String userPrompt) throws Exception {
        String endpoint=prefs.getString("remote_endpoint","").trim();
        if(!endpoint.isEmpty()){
            String token=SecureTokenStore.read(this);
            String model=prefs.getString("remote_model","pyz");
            ModelProvider provider=ModelProviderFactory.create(endpoint,model,token);
            return provider.generate(systemPrompt,
                Collections.singletonList(new ChatTurn(ChatTurn.Role.USER,userPrompt)),null);
        }
        if(LocalLlmBridge.isLoaded())return LocalLlmBridge.generateWithSystemPrompt(systemPrompt,userPrompt);
        throw new IllegalStateException("Chưa kết nối Free AI API. Mở Models → Free AI API Hub để cấu hình.");
    }

    String buildPrompt(String user,String priorHistory){
        String context="Bạn là trợ lý coding trong PyzAgent. Làm rõ yêu cầu, không bịa việc đã thực hiện. Ưu tiên Android Java minSdk 24. Khi đề xuất sửa code, nêu file, patch và cách kiểm thử.\nChế độ: "+mode+"\nDự án: "+prefs.getString("project","Untitled project")+"\n";
        if(!attachedName.isEmpty())context+="Tệp người dùng đã chọn: "+attachedName+"\n";
        if(!attachedText.isEmpty())context+="NỘI DUNG TỆP ĐÍNH KÈM (đã giới hạn kích thước):\\n"+attachedText+"\n";
        if("Plan".equals(mode))context+="Lập kế hoạch theo từng bước, kiến trúc, rủi ro và tiêu chí nghiệm thu.\n";
        else if("Code".equals(mode))context+="Hãy đóng vai coding agent: phân tích, nêu file cần thay đổi, cung cấp patch đầy đủ và test.\n";
        if(priorHistory!=null&&!priorHistory.trim().isEmpty()){
            String recent=priorHistory;
            if(recent.length()>3500)recent=recent.substring(recent.length()-3500);
            context+="LỊCH SỬ HỘI THOẠI GẦN ĐÂY (dùng để giữ ngữ cảnh, ưu tiên yêu cầu mới nhất):\n"+recent+"\n";
        }
        return context+"YÊU CẦU NGƯỜI DÙNG:\n"+user;
    }
    void sendToModel(){
        String message=composer.getText().toString().trim();
        if(message.isEmpty()){toast("Nhập yêu cầu trước đã");return;}
        String endpoint=prefs.getString("remote_endpoint","");
        ModelProvider provider;
        try{
            String token=endpoint.isEmpty()?"":SecureTokenStore.read(this);
            provider=ModelProviderFactory.create(endpoint,prefs.getString("remote_model","pyz"),token);
        }catch(Exception error){toast("Không đọc được token máy chủ: "+error.getMessage());return;}
        if(endpoint.isEmpty()){
            String path=prefs.getString("local_model_path","");
            if(path.isEmpty()||!new File(path).isFile()||!LocalLlmBridge.isLoaded()){
                toast("Chưa cấu hình AI. Mở Models và lưu API key Google Gemini mới, hoặc nạp GGUF offline.");return;
            }
        }
        String history=prefs.getString("chat_history","");
        String priorHistory=history;
        history+=(history.isEmpty()?"":"\n\n")+"YOU  ·  "+message;
        if(history.length()>10000)history=history.substring(history.length()-10000);
        prefs.edit().putString("chat_history",history).putString("last_user_request",message).apply();
        composer.setEnabled(false);
        toast(endpoint.isEmpty()?"PyzAgent đang chạy trên điện thoại…":"PyzAgent đang kết nối máy chủ riêng…");
        final String prompt=buildPrompt(message,priorHistory);
        aiExecutor.execute(()->{
            try{
                String answer=endpoint.isEmpty()?LocalLlmBridge.generate(prompt)
                    :provider.generate("Bạn là trợ lý PyzAgent. Trả lời yêu cầu của người dùng rõ ràng và trung thực.",
                        Collections.singletonList(new ChatTurn(ChatTurn.Role.USER,prompt)),null);
                String label=endpoint.isEmpty()?"LOCAL":"SELF-HOSTED";
                String updated=prefs.getString("chat_history","")+"\n\nPYZAGENT · "+label+"\n"+answer;
                if(updated.length()>12000)updated=updated.substring(updated.length()-12000);
                prefs.edit().putString("chat_history",updated).apply();
                runOnUiThread(()->{if(composer!=null)composer.setEnabled(true);toast("Đã có câu trả lời");showApp();});
            }catch(Throwable e){
                runOnUiThread(()->{if(composer!=null)composer.setEnabled(true);toast("AI lỗi: "+e.getMessage());});
            }
        });
    }
    void pickFile(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");
        startActivityForResult(i,41);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result==RESULT_OK&&data!=null&&data.getData()!=null){
            Uri u=data.getData();try{getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ignored){}
            if(request==42){importModel(u);return;}
            if(request==43){importProjectZip(u);return;}
            if(request==41){
                final String selectedName=getDisplayName(u);
                attachedName=selectedName;
                attachedText="";
                toast("Đang đọc tệp: "+selectedName);
                aiExecutor.execute(()->{
                    try{
                        String content=AttachmentTextReader.readText(this,u,selectedName);
                        runOnUiThread(()->{
                            attachedText=content;
                            toast("Đã đính kèm nội dung văn bản: "+selectedName);
                            showApp();
                        });
                    }catch(Exception error){
                        runOnUiThread(()->{
                            attachedText="";
                            toast("Đã chọn tên tệp nhưng không thể đọc nội dung: "+error.getMessage());
                            showApp();
                        });
                    }
                });
            }
        }
    }
}
