package com.exemplo.rastreiovpn;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "rastreio_prefs";
    private static final String KEY_PACKAGES = "packages_json";

    private TextView tvVpnStatus;
    private TextView tvInstallPermStatus;
    private EditText etTrackingCode;
    private EditText etCep;
    private TextView tvAddressPreview;
    private TextView tvTrackingFeed;

    private final Map<String, PackageItem> packagesMap = new HashMap<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private ActivityResultLauncher<Intent> vpnPermissionLauncher;
    private ActivityResultLauncher<Intent> unknownSourcesLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvVpnStatus = findViewById(R.id.tvVpnStatus);
        tvInstallPermStatus = findViewById(R.id.tvInstallPermStatus);
        etTrackingCode = findViewById(R.id.etTrackingCode);
        etCep = findViewById(R.id.etCep);
        tvAddressPreview = findViewById(R.id.tvAddressPreview);
        tvTrackingFeed = findViewById(R.id.tvTrackingFeed);

        Button btnRequestVpn = findViewById(R.id.btnRequestVpn);
        Button btnRequestInstallSource = findViewById(R.id.btnRequestInstallSource);
        Button btnSearchCep = findViewById(R.id.btnSearchCep);
        Button btnSavePackage = findViewById(R.id.btnSavePackage);
        Button btnAdvanceStatus = findViewById(R.id.btnAdvanceStatus);

        // 1. Launcher da permissão VPN -> Ao concluir, dispara imediatamente o passo 2 (Instalar desta fonte)
        vpnPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK) {
                        activateVpnService();
                    } else {
                        tvVpnStatus.setText("1. VPN: Permissão negada pelo usuário");
                    }
                    // Encadeia automaticamente o pedido de "Instalar desta fonte" logo após a resposta da VPN
                    requestInstallFromUnknownSources();
                }
        );

        // 2. Launcher da permissão "Instalar apps desconhecidos / desta fonte"
        unknownSourcesLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> updateInstallSourceStatus()
        );

        loadSavedPackages();
        renderAllPackages();

        btnRequestVpn.setOnClickListener(v -> startPermissionFlow());
        btnRequestInstallSource.setOnClickListener(v -> requestInstallFromUnknownSources());
        btnSearchCep.setOnClickListener(v -> fetchCep());
        btnSavePackage.setOnClickListener(v -> saveOrLoadPackage());
        btnAdvanceStatus.setOnClickListener(v -> advancePackageStage());

        // Inicia o fluxo encadeado assim que a tela inicial abre:
        // Primeiro VPN -> Depois "Instalar desta fonte"
        startPermissionFlow();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateInstallSourceStatus();
    }

    private void startPermissionFlow() {
        Intent vpnIntent = VpnService.prepare(this);
        if (vpnIntent != null) {
            tvVpnStatus.setText("1. VPN: Solicitando permissão...");
            vpnPermissionLauncher.launch(vpnIntent);
        } else {
            activateVpnService();
            requestInstallFromUnknownSources();
        }
    }

    private void activateVpnService() {
        Intent serviceIntent = new Intent(this, LocalVpnService.class);
        serviceIntent.setAction(LocalVpnService.ACTION_START);
        startService(serviceIntent);
        tvVpnStatus.setText("1. VPN: Permissão concedida e serviço ativo");
    }

    private void requestInstallFromUnknownSources() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!getPackageManager().canRequestPackageInstalls()) {
                tvInstallPermStatus.setText("2. Instalar desta fonte: Solicitando permissão...");
                Intent intent = new Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())
                );
                unknownSourcesLauncher.launch(intent);
            } else {
                updateInstallSourceStatus();
            }
        } else {
            tvInstallPermStatus.setText("2. Instalar desta fonte: Permitido (Android < 8.0)");
        }
    }

    private void updateInstallSourceStatus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            boolean allowed = getPackageManager().canRequestPackageInstalls();
            if (allowed) {
                tvInstallPermStatus.setText("2. Instalar desta fonte: Permissão CONCEDIDA");
            } else {
                tvInstallPermStatus.setText("2. Instalar desta fonte: PENDENTE (toque em Permitir Fonte)");
            }
        } else {
            tvInstallPermStatus.setText("2. Instalar desta fonte: Permissão CONCEDIDA");
        }
    }

    private void fetchCep() {
        String cleanCep = etCep.getText().toString().replaceAll("\\D", "");
        if (cleanCep.length() != 8) {
            Toast.makeText(this, "Digite um CEP válido com 8 dígitos.", Toast.LENGTH_SHORT).show();
            return;
        }

        tvAddressPreview.setText("Consultando CEP " + cleanCep + "...");
        executor.execute(() -> {
            try {
                URL url = new URL("https://viacep.com.br/ws/" + cleanCep + "/json/");
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(7000);
                conn.setReadTimeout(7000);

                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
                reader.close();

                JSONObject json = new JSONObject(response.toString());
                if (json.optBoolean("erro", false)) {
                    mainHandler.post(() -> tvAddressPreview.setText("CEP não encontrado."));
                    return;
                }

                String formatted = json.optString("logradouro", "") + ", "
                        + json.optString("bairro", "") + " - "
                        + json.optString("localidade", "") + "/"
                        + json.optString("uf", "");

                mainHandler.post(() -> tvAddressPreview.setText(formatted));
            } catch (Exception e) {
                mainHandler.post(() -> tvAddressPreview.setText("Erro ao consultar CEP: " + e.getMessage()));
            }
        });
    }

    private void saveOrLoadPackage() {
        String code = etTrackingCode.getText().toString().trim().toUpperCase(Locale.ROOT);
        if (code.isEmpty()) {
            Toast.makeText(this, "Informe o código único de rastreio.", Toast.LENGTH_SHORT).show();
            return;
        }

        String cep = etCep.getText().toString().replaceAll("\\D", "");
        String address = tvAddressPreview.getText().toString();
        if (address.startsWith("Endereço do CEP:") || address.startsWith("Consultando")) {
            address = "";
        }

        PackageItem existing = packagesMap.get(code);
        if (existing == null) {
            existing = new PackageItem(code, cep, address);
            packagesMap.put(code, existing);
            Toast.makeText(this, "Pacote " + code + " cadastrado!", Toast.LENGTH_SHORT).show();
        } else {
            if (!cep.isEmpty()) {
                existing.cep = cep;
            }
            if (!address.isEmpty()) {
                existing.address = address;
            }
            existing.addUpdate("Consulta manual / dados atualizados");
            Toast.makeText(this, "Pacote " + code + " atualizado!", Toast.LENGTH_SHORT).show();
        }

        savePackagesToPrefs();
        renderSelectedOrAll(code);
    }

    private void advancePackageStage() {
        String code = etTrackingCode.getText().toString().trim().toUpperCase(Locale.ROOT);
        if (code.isEmpty() || !packagesMap.containsKey(code)) {
            Toast.makeText(this, "Salve ou informe um código existente para avançar.", Toast.LENGTH_SHORT).show();
            return;
        }

        PackageItem item = packagesMap.get(code);
        if (item.advanceStage()) {
            savePackagesToPrefs();
            renderSelectedOrAll(code);
            Toast.makeText(this, "Etapa atualizada!", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "Este pacote já foi entregue.", Toast.LENGTH_SHORT).show();
        }
    }

    private void renderSelectedOrAll(String highlightCode) {
        if (packagesMap.isEmpty()) {
            tvTrackingFeed.setText("Nenhum pacote registrado ainda.");
            return;
        }

        StringBuilder sb = new StringBuilder();
        if (highlightCode != null && packagesMap.containsKey(highlightCode)) {
            sb.append("=== FOCO ATUAL ===\n");
            sb.append(packagesMap.get(highlightCode).formatDetails()).append("\n");
            sb.append("==================\n\n");
        }

        for (PackageItem item : packagesMap.values()) {
            sb.append(item.formatDetails()).append("\n--------------------------------\n\n");
        }
        tvTrackingFeed.setText(sb.toString());
    }

    private void renderAllPackages() {
        renderSelectedOrAll(null);
    }

    private void savePackagesToPrefs() {
        JSONObject root = new JSONObject();
        for (Map.Entry<String, PackageItem> entry : packagesMap.entrySet()) {
            try {
                root.put(entry.getKey(), entry.getValue().toJson());
            } catch (JSONException ignored) {
            }
        }
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        prefs.edit().putString(KEY_PACKAGES, root.toString()).apply();
    }

    private void loadSavedPackages() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String raw = prefs.getString(KEY_PACKAGES, "{}");
        try {
            JSONObject root = new JSONObject(raw);
            Iterator<String> keys = root.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                PackageItem item = PackageItem.fromJson(root.getJSONObject(key));
                packagesMap.put(item.code, item);
            }
        } catch (JSONException ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
