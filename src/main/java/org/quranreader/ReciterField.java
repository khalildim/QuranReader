package org.quranreader;

import javafx.scene.control.ListView;
import models.Reciter;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;

import java.util.ArrayList;
import java.util.List;


public class ReciterField {
    ListView<Reciter> listView = new ListView<>();
    public ReciterField() {
        listView.getItems().addAll(loadReciters());
    }

    public ListView<Reciter> getListView() {
        return listView;
    }

    private List<Reciter> loadReciters() {
        List<Reciter> list = new ArrayList<>();
        JsonParser parser = new JsonParser("src/main/resources/reciters.json");
        JSONObject mainJson = parser.getData();
        JSONArray reciters = (JSONArray) mainJson.get("reciters");
        /*************** First Name ****************/
        for (Object obj : reciters) {
            JSONObject reciter = (JSONObject) obj;

            String id = (String) reciter.get("id");
            String name = (String) reciter.get("name");
            String basePath = (String) reciter.get("basePath");
            String filePattern = (String) reciter.get("filePattern");
            Reciter re = new Reciter(id,name,basePath,filePattern);
            list.add(re);

        }

        return list;
    }
}
