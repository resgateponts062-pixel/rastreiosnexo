package com.exemplo.rastreiovpn;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class PackageItem {
    public static final String[] STAGES = {
            "Postado / Objeto recebido na unidade",
            "Em trânsito entre centros de distribuição",
            "Chegou à unidade de destino",
            "Saiu para entrega ao destinatário",
            "Entregue com sucesso"
    };

    public String code;
    public String cep;
    public String address;
    public int stageIndex;
    public List<String> updates;

    public PackageItem(String code, String cep, String address) {
        this.code = code.trim().toUpperCase(Locale.ROOT);
        this.cep = cep;
        this.address = address;
        this.stageIndex = 0;
        this.updates = new ArrayList<>();
        addUpdate(STAGES[0]);
    }

    public void addUpdate(String description) {
        String now = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(new Date());
        updates.add(0, "[" + now + "] " + description);
    }

    public boolean advanceStage() {
        if (stageIndex < STAGES.length - 1) {
            stageIndex++;
            addUpdate(STAGES[stageIndex]);
            return true;
        }
        return false;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("code", code);
        obj.put("cep", cep);
        obj.put("address", address);
        obj.put("stageIndex", stageIndex);
        JSONArray arr = new JSONArray(updates);
        obj.put("updates", arr);
        return obj;
    }

    public static PackageItem fromJson(JSONObject obj) throws JSONException {
        PackageItem item = new PackageItem(
                obj.getString("code"),
                obj.optString("cep", ""),
                obj.optString("address", "")
        );
        item.stageIndex = obj.optInt("stageIndex", 0);
        item.updates.clear();
        JSONArray arr = obj.optJSONArray("updates");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                item.updates.add(arr.getString(i));
            }
        }
        return item;
    }

    public String formatDetails() {
        StringBuilder sb = new StringBuilder();
        sb.append("Código: ").append(code).append("\n");
        sb.append("Status atual: ").append(STAGES[Math.min(stageIndex, STAGES.length - 1)]).append("\n");
        sb.append("CEP: ").append(cep.isEmpty() ? "N/A" : cep).append("\n");
        sb.append("Destino: ").append(address.isEmpty() ? "Não informado" : address).append("\n\n");
        sb.append("Atualizações:\n");
        for (String u : updates) {
            sb.append("• ").append(u).append("\n");
        }
        return sb.toString();
    }
}
