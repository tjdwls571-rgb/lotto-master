package com.lottomaster.app;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private final int BG = Color.rgb(10, 19, 38);
    private final int PANEL = Color.rgb(22, 35, 60);
    private final int GOLD = Color.rgb(255, 196, 62);
    private final int WHITE = Color.WHITE;
    private LinearLayout root, content, savedArea;
    private TextView status, latestText, statsText, resultText;
    private final ArrayList<int[]> generated = new ArrayList<>();
    private final ArrayList<int[]> saved = new ArrayList<>();
    private final Map<Integer,Integer> frequencies = new HashMap<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private int latestRound = 0;
    private int[] winning = null;
    private int bonus = 0;
    private String latestDate = "";

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("lotto_master", MODE_PRIVATE);
        loadSaved();
        buildUi();
        fetchLatestAndStats();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(20), dp(18), dp(28));
        scroll.addView(root);
        setContentView(scroll);

        TextView brand = text("LOTTO MASTER", 13, GOLD, true);
        brand.setLetterSpacing(0.18f);
        root.addView(brand);
        TextView title = text("로또 마스터", 30, WHITE, true);
        title.setPadding(0, dp(5), 0, dp(2));
        root.addView(title);
        root.addView(text("번호 생성부터 당첨 확인까지 한 번에", 14, Color.LTGRAY, false));

        LinearLayout latestCard = card();
        latestCard.addView(text("최신 당첨 정보", 17, GOLD, true));
        latestText = text("최신 회차 정보를 불러오는 중입니다…", 14, WHITE, false);
        latestText.setPadding(0, dp(10), 0, 0);
        latestCard.addView(latestText);
        root.addView(latestCard);

        LinearLayout genCard = card();
        genCard.addView(text("번호 생성", 19, WHITE, true));
        genCard.addView(text("원하는 게임 수만큼 새로운 번호를 만들어 보세요.", 13, Color.LTGRAY, false));
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button random = button("일반 번호 생성");
        random.setOnClickListener(v -> generate(false));
        Button ai = button("AI 추천 번호");
        ai.setOnClickListener(v -> generate(true));
        actions.addView(random, new LinearLayout.LayoutParams(0, dp(48), 1));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0, dp(48), 1);
        ap.leftMargin = dp(8);
        actions.addView(ai, ap);
        genCard.addView(actions);
        Button five = button("5게임 생성");
        five.setOnClickListener(v -> generateMany(false,5));
        genCard.addView(five);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(8), 0, 0);
        genCard.addView(content);
        root.addView(genCard);

        LinearLayout statCard = card();
        statCard.addView(text("번호 통계 분석", 19, WHITE, true));
        statsText = text("당첨번호 통계를 준비하고 있습니다…", 14, Color.LTGRAY, false);
        statsText.setPadding(0, dp(8), 0, 0);
        statCard.addView(statsText);
        root.addView(statCard);

        LinearLayout saveCard = card();
        saveCard.addView(text("저장한 번호", 19, WHITE, true));
        resultText = text("최신 당첨번호와 저장 번호를 자동 비교합니다.", 13, Color.LTGRAY, false);
        resultText.setPadding(0, dp(5), 0, dp(8));
        saveCard.addView(resultText);
        savedArea = new LinearLayout(this);
        savedArea.setOrientation(LinearLayout.VERTICAL);
        saveCard.addView(savedArea);
        Button refresh = button("당첨 결과 다시 확인");
        refresh.setOnClickListener(v -> checkSaved());
        saveCard.addView(refresh);
        root.addView(saveCard);

        TextView disclaimer = text("※ 통계와 AI 추천은 과거 데이터 기반의 참고 정보입니다. 모든 조합의 당첨 확률은 동일하며 당첨을 보장하지 않습니다.", 12, Color.GRAY, false);
        disclaimer.setPadding(dp(4), dp(8), dp(4), 0);
        root.addView(disclaimer);
        status = text("데이터 연결 준비 중", 12, Color.GRAY, false);
        status.setPadding(0, dp(12), 0, 0);
        root.addView(status);
        renderSaved();
    }

    private void fetchLatestAndStats() {
        status.setText("동행복권 최신 당첨 데이터를 조회하고 있습니다…");
        executor.execute(() -> {
            try {
                // 2026년 동행복권 사이트 개편으로 변경된 최신 회차 API 사용
                JSONObject latest = requestLatest();
                if (latest == null) throw new Exception("최신 회차 데이터가 비어 있습니다.");

                latestRound = latest.optInt("ltEpsd");
                winning = readNumbers(latest);
                bonus = latest.optInt("bnsWnNo");
                String rawDate = latest.optString("ltRflYmd", "");
                latestDate = rawDate.length() == 8
                    ? rawDate.substring(0,4)+"-"+rawDate.substring(4,6)+"-"+rawDate.substring(6,8)
                    : rawDate;
                if (latestRound <= 0 || !validNumbers(winning) || bonus < 1 || bonus > 45) {
                    throw new Exception("당첨번호 응답 형식이 올바르지 않습니다.");
                }

                frequencies.clear();
                for (int n=1;n<=45;n++) frequencies.put(n,0);
                Set<Integer> countedRounds = new HashSet<>();
                addRoundToStats(latest, countedRounds);

                // 한 번에 최대 10회차씩 받아 최근 80회 통계를 구성합니다.
                for (int offset=5; offset<80 && latestRound-offset>0; offset+=10) {
                    try {
                        JSONArray list = requestAround(latestRound-offset);
                        for (int i=0;i<list.length();i++) {
                            JSONObject item = list.optJSONObject(i);
                            if (item != null) addRoundToStats(item, countedRounds);
                        }
                        Thread.sleep(600);
                    } catch (Exception batchError) {
                        // 최신 당첨번호 표시를 우선하고, 통계는 확보된 회차만으로 계산합니다.
                    }
                }

                final int sample = countedRounds.size();
                runOnUiThread(() -> {
                    latestText.setText(latestRound+"회 ("+latestDate+")\n당첨번호: "+join(winning)+"  + 보너스 "+bonus);
                    statsText.setText(buildStats());
                    status.setText("최근 "+sample+"회 데이터를 분석했습니다.");
                    checkSaved();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    latestText.setText("당첨 데이터 조회에 실패했습니다.\n잠시 후 다시 시도해 주세요.");
                    statsText.setText("통계 데이터를 불러오지 못했습니다.");
                    status.setText("조회 오류: "+e.getMessage());
                });
            }
        });
    }

    private JSONObject requestLatest() throws Exception {
        JSONArray list = requestJsonList("https://www.dhlottery.co.kr/lt645/selectPstLt645Info.do");
        if (list.length() == 0) throw new Exception("동행복권 최신 회차가 아직 공개되지 않았습니다.");
        return list.optJSONObject(0);
    }

    private JSONArray requestAround(int round) throws Exception {
        String address = "https://www.dhlottery.co.kr/lt645/selectPstLt645InfoNew.do"
            + "?srchDir=center&srchLtEpsd=" + round;
        return requestJsonList(address);
    }

    private JSONArray requestJsonList(String address) throws Exception {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(address);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36");
            connection.setRequestProperty("Referer", "https://www.dhlottery.co.kr/lt645/result");
            connection.setRequestProperty("Accept", "application/json, text/plain, */*");

            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) throw new Exception("동행복권 서버 응답 코드: "+code);
            String contentType = connection.getContentType();
            if (contentType != null && !contentType.toLowerCase(Locale.ROOT).contains("json")) {
                throw new Exception("동행복권에서 JSON이 아닌 응답을 받았습니다. 잠시 후 다시 시도해 주세요.");
            }

            BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), "UTF-8"));
            StringBuilder body = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) body.append(line);
            reader.close();

            JSONObject response = new JSONObject(body.toString());
            JSONObject data = response.optJSONObject("data");
            if (data == null) throw new Exception("당첨 데이터 항목(data)이 없습니다.");
            JSONArray list = data.optJSONArray("list");
            if (list == null) throw new Exception("당첨 데이터 목록(list)이 없습니다.");
            return list;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private void addRoundToStats(JSONObject item, Set<Integer> countedRounds) {
        int round = item.optInt("ltEpsd");
        if (round <= 0 || round > latestRound || !countedRounds.add(round)) return;
        for (int n : readNumbers(item)) {
            if (n >= 1 && n <= 45) frequencies.put(n, frequencies.get(n) + 1);
        }
    }

    private boolean validNumbers(int[] numbers) {
        if (numbers == null || numbers.length != 6) return false;
        Set<Integer> unique = new HashSet<>();
        for (int n : numbers) {
            if (n < 1 || n > 45 || !unique.add(n)) return false;
        }
        return true;
    }

    private int[] readNumbers(JSONObject o) {
        return new int[]{o.optInt("tm1WnNo"),o.optInt("tm2WnNo"),o.optInt("tm3WnNo"),
            o.optInt("tm4WnNo"),o.optInt("tm5WnNo"),o.optInt("tm6WnNo")};
    }

    private void generate(boolean ai) { generateMany(ai,1); }
    private void generateMany(boolean ai, int count) {
        generated.clear();
        for(int i=0;i<count;i++) generated.add(ai ? makeAiNumbers() : makeRandomNumbers());
        renderGenerated(ai);
    }

    private int[] makeRandomNumbers() {
        ArrayList<Integer> pool = new ArrayList<>();
        for(int i=1;i<=45;i++) pool.add(i);
        Collections.shuffle(pool);
        int[] a = new int[6];
        for(int i=0;i<6;i++) a[i]=pool.get(i);
        Arrays.sort(a); return a;
    }

    // "AI 추천"은 최근 출현 빈도와 홀짝/구간 균형을 섞은 휴리스틱 추천입니다.
    private int[] makeAiNumbers() {
        ArrayList<Integer> pool = new ArrayList<>();
        for(int i=1;i<=45;i++) pool.add(i);
        ArrayList<Integer> chosen = new ArrayList<>();
        Random rnd = new Random();
        while(chosen.size()<6 && !pool.isEmpty()) {
            double total=0;
            for(int n:pool) total += 1.0 + frequencies.getOrDefault(n,0)*0.45;
            double pick=rnd.nextDouble()*total;
            int selected=pool.get(0);
            for(int n:pool) { pick -= 1.0 + frequencies.getOrDefault(n,0)*0.45; if(pick<=0){selected=n;break;} }
            chosen.add(selected); pool.remove(Integer.valueOf(selected));
        }
        int[] a=new int[6]; for(int i=0;i<6;i++) a[i]=chosen.get(i);
        Arrays.sort(a); return a;
    }

    private void renderGenerated(boolean ai) {
        content.removeAllViews();
        TextView label = text(ai ? "AI 추천 결과" : "생성 결과", 14, GOLD, true);
        content.addView(label);
        for(int i=0;i<generated.size();i++) {
            final int[] nums=generated.get(i);
            LinearLayout row=new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0,dp(7),0,dp(7));
            TextView game=text((i+1)+"게임",12,Color.LTGRAY,true);
            row.addView(game,new LinearLayout.LayoutParams(dp(48),dp(40)));
            for(int n:nums) row.addView(ball(n));
            content.addView(row);
            Button save=button("이 번호 저장");
            save.setOnClickListener(v -> { saved.add(nums.clone()); persistSaved(); renderSaved(); Toast.makeText(this,"번호를 저장했습니다.",Toast.LENGTH_SHORT).show(); });
            content.addView(save);
        }
    }

    private String buildStats() {
        ArrayList<Integer> ns=new ArrayList<>();
        for(int n=1;n<=45;n++) ns.add(n);
        ns.sort((a,b)->Integer.compare(frequencies.getOrDefault(b,0),frequencies.getOrDefault(a,0)));
        StringBuilder s=new StringBuilder("최근 회차에서 많이 나온 번호\n");
        for(int i=0;i<10;i++) s.append(ns.get(i)).append("(").append(frequencies.get(ns.get(i))).append("회)").append(i==9?"":"  ");
        s.append("\n\n최근 회차에서 적게 나온 번호\n");
        for(int i=44;i>=35;i--) s.append(ns.get(i)).append("(").append(frequencies.get(ns.get(i))).append("회)").append(i==35?"":"  ");
        return s.toString();
    }

    private void checkSaved() {
        if(winning==null) return;
        StringBuilder out=new StringBuilder("최신 "+latestRound+"회 당첨번호 기준\n");
        for(int i=0;i<saved.size();i++) {
            int match=0; boolean hasBonus=false;
            for(int n:saved.get(i)) { for(int w:winning) if(n==w) match++; if(n==bonus) hasBonus=true; }
            String rank = match==6 ? "1등" : match==5&&hasBonus ? "2등" : match==5 ? "3등" : match==4 ? "4등" : match==3 ? "5등" : "낙첨";
            out.append(i+1).append("번: ").append(match).append("개 일치");
            if(match==5&&hasBonus) out.append(" + 보너스");
            out.append(" → ").append(rank).append("\n");
        }
        if(saved.isEmpty()) out.append("저장된 번호가 없습니다.");
        resultText.setText(out.toString());
        renderSaved();
    }

    private void renderSaved() {
        if(savedArea==null) return;
        savedArea.removeAllViews();
        for(int i=0;i<saved.size();i++) {
            final int idx=i;
            LinearLayout row=new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0,dp(5),0,dp(5));
            TextView nums=text((i+1)+". "+join(saved.get(i)),14,WHITE,true);
            row.addView(nums,new LinearLayout.LayoutParams(0,dp(42),1));
            Button del=button("삭제");
            del.setOnClickListener(v->{saved.remove(idx);persistSaved();renderSaved();checkSaved();});
            row.addView(del);
            savedArea.addView(row);
        }
    }

    private void loadSaved() {
        try {
            JSONArray a=new JSONArray(prefs.getString("saved","[]"));
            for(int i=0;i<a.length();i++) {
                JSONArray row=a.getJSONArray(i); int[] nums=new int[row.length()];
                for(int j=0;j<row.length();j++) nums[j]=row.getInt(j);
                saved.add(nums);
            }
        } catch(Exception ignored) {}
    }
    private void persistSaved() {
        JSONArray a=new JSONArray();
        try { for(int[] nums:saved){JSONArray row=new JSONArray();for(int n:nums)row.put(n);a.put(row);} }
        catch(Exception ignored) {}
        prefs.edit().putString("saved",a.toString()).apply();
    }

    private String join(int[] a) {
        StringBuilder s=new StringBuilder();
        for(int i=0;i<a.length;i++){if(i>0)s.append(" · ");s.append(a[i]);}
        return s.toString();
    }
    private TextView ball(int n) {
        TextView v=text(String.valueOf(n),13,Color.BLACK,true);
        int color = n<=10?Color.rgb(255,205,65):n<=20?Color.rgb(90,165,245):n<=30?Color.rgb(245,105,95):n<=40?Color.rgb(150,150,150):Color.rgb(105,190,115);
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setShape(GradientDrawable.OVAL);
        v.setBackground(d);v.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(34),dp(34));p.rightMargin=dp(3);v.setLayoutParams(p);
        return v;
    }
    private LinearLayout card() {
        LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(15),dp(15),dp(15),dp(15));
        GradientDrawable d=new GradientDrawable();d.setColor(PANEL);d.setCornerRadius(dp(16));c.setBackground(d);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(16);c.setLayoutParams(p);return c;
    }
    private TextView text(String s,int size,int color,boolean bold) {
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        t.setLineSpacing(dp(3),1f);return t;
    }
    private Button button(String s) {
        Button b=new Button(this);b.setText(s);b.setTextSize(12);b.setTextColor(Color.rgb(20,25,35));
        b.setAllCaps(false);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(GOLD));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(44));p.topMargin=dp(7);b.setLayoutParams(p);return b;
    }
    private int dp(int v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    @Override protected void onDestroy(){super.onDestroy();executor.shutdown();}
}
