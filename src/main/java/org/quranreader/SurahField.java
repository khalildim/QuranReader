package org.quranreader;

import javafx.scene.control.ListView;
import models.Surah;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class SurahField {
    ListView<Surah> listView = new ListView<>();
    public SurahField(){
        listView.getItems().addAll(loadSurahList());

    }
    public ListView<Surah> getListView(){
        return listView;
    }

    private List<Surah> loadSurahList(){
        List<Surah> list = new ArrayList<>();
        JsonParser parser = new JsonParser("src/main/resources/surah.json");
        JSONObject mainJson = parser.getData();
        JSONArray surahs = (JSONArray) mainJson.get("surah");

        for (Object obj : surahs){
            JSONObject surah_model = (JSONObject) obj;
            System.out.println(surah_model.get("number"));
            int number = Math.toIntExact((long) surah_model.get("number"));
            String name = (String) surah_model.get("name");
            String name_ar = (String) surah_model.get("name_ar");
            Surah surah = new Surah(number,name,name_ar);
            list.add(surah);

        }
        return list;
    }
}
