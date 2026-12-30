package org.quranreader;

import com.google.gson.reflect.TypeToken;
import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import javafx.animation.*;
import javafx.application.*;
import javafx.beans.property.*;
import javafx.collections.*;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.stage.*;
import javafx.util.Duration;
import javafx.util.StringConverter;
import org.quranreader.data.*;
import org.quranreader.model.*;
import org.quranreader.net.*;
import org.quranreader.ui.*;

public final class QuranReaderApp extends Application {
    private final ExecutorService io=Executors.newVirtualThreadPerTaskExecutor();
    private final Map<String,Download> downloads=new HashMap<>();
    private List<Recitation> catalogue=List.of();
    private Store store;
    private AppPaths paths;
    private QuranText quran;
    private TafsirText tafsir;
    private Mp3QuranClient api;
    private DownloadManager manager;
    private SurahPlayer player;
    private I18n i18n;
    private Stage stage;
    private BorderPane root;
    private TabPane tabs;
    private ReaderPane reader;
    private DownloadsPane library;
    private ReciterPicker reciters;
    private Button reciterChoice;
    private Dialog<Void> reciterDialog;
    private TextField surahSearch;
    private Slider fontSlider;
    private Rectangle2D windowBounds;
    private TrayController tray;
    private final WindowsStartup startup=new WindowsStartup();
    private final BooleanProperty startWithWindows=new SimpleBooleanProperty(),keepRunning=new SimpleBooleanProperty();
    private boolean startupLoading;
    private SuggestionsPane suggestions;
    private FeedbackController feedback;
    private UpdateController updates;
    private UpdatesPane updatesPane;
    private DuaController duas;
    private DuasPane duasPane;
    private ListView<QuranText.Surah> surahs;
    private Label notice;
    private String connection="cached";
    private Recitation selectedRecitation;
    private int selectedSurah=1;
    private String playingCode;
    private int playingSurah;
    private boolean played,closing,syncing;
    private long selectionGeneration;
    private Timeline autosave;
    private Future<?> catalogueRequest,selectionRequest;
    private FileChannel lockChannel;
    private FileLock appLock;
    private ListView<Store.Progress> listeningList;
    private ListView<Store.Reading> readingList;
    private ListView<Store.Bookmark> bookmarkList;

    @Override public void start(Stage stage) {
        this.stage=stage;
        boolean background=getParameters()!=null&&getParameters().getRaw().contains(WindowsStartup.BACKGROUND);
        try {
            paths=AppPaths.user();
            lockChannel=FileChannel.open(paths.root().resolve("app.lock"),StandardOpenOption.CREATE,StandardOpenOption.WRITE);
            appLock=lockChannel.tryLock();
            if(appLock==null&&(background||SingleInstance.requestShow(paths.signals(),4000))){Platform.exit();return;}
            if(appLock==null)throw new IOException("Quran Reader is already open for this data folder. / التطبيق مفتوح بالفعل.");
            store=new Store(paths.database());quran=new QuranText();
            // A damaged tafsir must never be shown, but must not prevent Quran/audio use.
            try {tafsir=new TafsirText(quran);} catch(IOException failure) {failure.printStackTrace();}
            try(var font= getClass().getResourceAsStream("/fonts/AmiriQuran-Regular.ttf")){
                if(font==null||Font.loadFont(font,32)==null)throw new IOException("Quran font could not be loaded.");
            }
            i18n=new I18n(store.getPreference("language","ar"));
            api=new Mp3QuranClient(store);player=new SurahPlayer();
            feedback=new FeedbackController(store,new FeedbackClient(AppInfo.feedbackKey(),AppInfo.version()),io);
            updates=new UpdateController(store,paths,io);
            try {
                var duaLibrary=new DuaLibrary(store,quran);
                var popup=new DesktopDuaPopup(failure->fx(()->{if(duas!=null)duas.failed();}));
                duas=new DuaController(duaLibrary,new Adhkar(store,quran),popup,DuaController.timer(),()->i18n,this::isDark);
            } catch(RuntimeException failure){failure.printStackTrace();}
            player.speed(numberPreference("speed",1,.5,2));
            downloads.putAll(store.downloads().stream().collect(java.util.stream.Collectors.toMap(Download::key,Function.identity())));
            manager=new DownloadManager(store,paths,api,quran,d -> fx(() -> onDownload(d)));
            loadCachedCatalogue();
            selectedSurah=(int)numberPreference("surah",1,1,114);
            String saved=store.getPreference("recitation","mahmoud-husary/r1");
            selectedRecitation=catalogue.stream().filter(r -> r.code().equals(saved)).findFirst().orElse(catalogue.isEmpty()?null:catalogue.getFirst());
            player.positionProperty().addListener((o,old,value) -> {if(reader!=null)reader.refresh();});
            player.durationProperty().addListener((o,old,value) -> {if(reader!=null)reader.refresh();});
            player.ayahProperty().addListener((o,old,value) -> {if(reader!=null)reader.highlight();});
            player.stateProperty().addListener((o,old,value) -> {
                if(value==SurahPlayer.State.PLAYING)played=true;
                if(reader!=null)reader.refresh();
                if(value==SurahPlayer.State.PAUSED||value==SurahPlayer.State.FINISHED)savePosition();
            });
            player.onFinished(() -> {
                savePosition();
                if(Boolean.parseBoolean(store.getPreference("autoNext","false"))&&selectedRecitation!=null) {
                    for(int n=selectedSurah+1;n<=114;n++){
                        var d=downloads.get(selectedRecitation.code()+":"+n);
                        if(d!=null&&d.ready()){selectSurah(n,true);break;}
                    }
                }
            });
            keepRunning.set(Boolean.parseBoolean(store.getPreference("keepRunning","false")));
            keepRunning.addListener((o,old,value) -> store.setPreference("keepRunning",value.toString()));
            loadStartup();
            buildScene();
            var icon=getClass().getResource("/images/quran.png");if(icon!=null)stage.getIcons().add(new Image(icon.toExternalForm()));
            stage.setMinWidth(900);stage.setMinHeight(600);restoreWindow();
            // The window can close while the application, its reminders and playback continue.
            Platform.setImplicitExit(false);
            stage.setOnCloseRequest(e -> {e.consume();closeWindow();});
            tray=new TrayController(this::openWindow,this::trayMenu,stage::getScene);
            tray.install(i18n.text("app"),ready -> {if(!ready&&!closing&&!stage.isShowing())openWindow();});
            io.submit(() -> SingleInstance.listen(paths.signals(),() -> {
                var show=new FutureTask<Void>(() -> {openWindow();return null;});
                Platform.runLater(show);
                try {show.get(3,TimeUnit.SECONDS);}
                catch(InterruptedException e){show.cancel(false);Thread.currentThread().interrupt();throw new CompletionException(e);}
                catch(ExecutionException|TimeoutException e){show.cancel(false);throw new CompletionException(e);}
            }));
            if(!background)stage.show();
            surahs.scrollTo(Math.max(0,selectedSurah-3));
            prepareSelection(false);
            refreshCatalogue();
            updates.start();
            if(duas!=null)duas.start();
            autosave=new Timeline(new KeyFrame(Duration.seconds(5),e -> savePosition()));
            autosave.setCycleCount(Timeline.INDEFINITE);autosave.play();
        } catch(Exception e) {
            e.printStackTrace();
            Alert alert=new Alert(Alert.AlertType.ERROR,e.getMessage());
            alert.setHeaderText("Quran Reader / قارئ القرآن");alert.showAndWait();Platform.exit();
        }
    }

    private void buildScene() {
        int selectedTab=tabs==null?0:tabs.getSelectionModel().getSelectedIndex();
        if(suggestions!=null)suggestions.close();
        if(updatesPane!=null)updatesPane.close();
        if(duasPane!=null)duasPane.close();
        syncing=true;
        root=new BorderPane();root.getStyleClass().add("app-root");
        root.setNodeOrientation(i18n.arabic()?NodeOrientation.RIGHT_TO_LEFT:NodeOrientation.LEFT_TO_RIGHT);
        Label brand=new Label(i18n.text("app"));brand.getStyleClass().add("brand");
        Label tagline=new Label(i18n.text("tagline"));tagline.getStyleClass().add("muted");
        Region space=new Region();HBox.setHgrow(space,Priority.ALWAYS);
        Button language=new Button(i18n.arabic()?"English":"العربية");language.setId("language");
        language.setOnAction(e -> {
            store.setPreference("language",i18n.arabic()?"en":"ar");
            i18n=new I18n(store.getPreference("language","ar"));buildScene();
        });
        Button theme=new Button(i18n.text(isDark()?"light":"dark"));theme.setId("theme");
        theme.setOnAction(e -> {store.setPreference("theme",isDark()?"light":"dark");applyTheme();theme.setText(i18n.text(isDark()?"light":"dark"));});
        Button updateNotice=new Button(i18n.text("updatesReady"));
        updateNotice.visibleProperty().bind(updates.stateProperty().isEqualTo(UpdateController.State.READY));
        updateNotice.managedProperty().bind(updateNotice.visibleProperty());
        updateNotice.setMinWidth(Region.USE_PREF_SIZE);
        updateNotice.setOnAction(e -> tabs.getSelectionModel().select(4));
        HBox brandRow=new HBox(14,new VBox(4,brand,tagline),space,updateNotice,theme,language);brandRow.setAlignment(Pos.CENTER_LEFT);
        reciters=new ReciterPicker(i18n,this::recitationName,(chosen,localOnly) -> {
            if(reciterDialog!=null)reciterDialog.close();
            if(localOnly||!chosen.equals(selectedRecitation))chooseRecitation(chosen,localOnly);
        },this::refreshCatalogue);
        if(catalogue.isEmpty())connection="noCatalogue";
        reciters.status(i18n.text(connection));
        reciterChoice=new Button();reciterChoice.setId("reciter-options");reciterChoice.setMinWidth(0);
        reciterChoice.setTooltip(new Tooltip(i18n.text("reciterOptions")));
        reciterChoice.setOnAction(e -> {
            reciterDialog=LayoutSupport.window(stage.getScene(),i18n,i18n.text("reciterOptions"),reciters,560,600);
            Platform.runLater(reciters::open);
            try {reciterDialog.showAndWait();} finally {reciterDialog.getDialogPane().setContent(null);reciterDialog=null;}
        });
        brandRow.getChildren().add(1,reciterChoice);
        var header=new VBox(brandRow);header.getStyleClass().add("header");root.setTop(header);
        VBox surahSidebar=sidebar();root.setLeft(surahSidebar);
        Runnable resizeHeader=() -> {
            boolean compact=root.getWidth()<1150||root.getHeight()<820;
            LayoutSupport.shown(tagline,!compact);surahSidebar.setPrefWidth(compact?210:245);
        };
        root.widthProperty().addListener((o,old,value)->resizeHeader.run());
        root.heightProperty().addListener((o,old,value)->resizeHeader.run());resizeHeader.run();
        reader=new ReaderPane(i18n,player,new ReaderPane.Actions(){
            public void download(){enqueue(selectedSurah);}
            public void previous(){selectSurah(Math.max(1,selectedSurah-1),false);}
            public void next(){selectSurah(Math.min(114,selectedSurah+1),false);}
            public void reading(int surah,int ayah){store.reading(surah,ayah,false);}
            public void bookmark(int surah,int ayah){
                store.toggleBookmark(surah,ayah);message(bookmarks(surah).contains(ayah)?"bookmarkAdded":"bookmarkRemoved");
            }
            public Set<Integer> bookmarks(int surah){
                return store.bookmarks().stream().filter(b -> b.surah()==surah).map(Store.Bookmark::ayah)
                        .collect(java.util.stream.Collectors.toSet());
            }
            public void notice(String key){message(key);}
            public void zoom(int direction){zoomText(direction);}
            public void markRead(int surah){store.reading(surah,quran.surah(surah).verses().size(),true);message("markedRead");}
            public void setting(String key,String value){store.setPreference(key,value);}
            public void tafsir(int surah,int ayah){openTafsir(surah,ayah);}
        },numberPreference("fontSize",32,22,48),Boolean.parseBoolean(store.getPreference("follow","true")),numberPreference("speed",1,.5,2));
        library=new DownloadsPane(i18n,quran,downloads,new DownloadsPane.Actions(){
            public void download(int surah){enqueue(surah);}
            public void pause(int surah){if(selectedRecitation!=null)manager.pause(selectedRecitation.code(),surah);}
            public void remove(int surah){removeDownload(surah);}
            public void all(){
                if(selectedRecitation==null){message("selectReciter");return;}
                if(confirm(i18n.text("downloadConfirm",selectedRecitation.surahs().size()))){
                    for(int n:selectedRecitation.surahs())enqueue(n);message("allQueued");
                }
            }
            public void pauseAll(){manager.pauseAll();}
        });
        library.recitation(selectedRecitation);
        tabs=new TabPane();tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        suggestions=new SuggestionsPane(i18n,feedback);
        tabs.getTabs().addAll(tab("read",reader),tab("library",library),tab("history",historyPane()),tab("bookmarks",bookmarksPane()),tab("settings",settingsPane()));
        if(duas!=null){duasPane=new DuasPane(i18n,duas);tabs.getTabs().add(tab("duas",duasPane));}
        else tabs.getTabs().add(tab("duas",wrapped("duaDataError")));
        tabs.getSelectionModel().selectedIndexProperty().addListener((o,old,value) -> {
            LayoutSupport.shown(surahSidebar,value.intValue()<4);
            if(value.intValue()==2||value.intValue()==3){savePosition();refreshHistory();}
        });
        root.setCenter(new AdaptiveTabs(tabs,i18n));
        notice=new Label(i18n.text("welcome"));notice.getStyleClass().add("notice");notice.setWrapText(true);
        notice.setMaxWidth(Double.MAX_VALUE);notice.setPadding(new Insets(6,24,6,24));root.setBottom(notice);
        Scene scene=stage.getScene();
        if(scene==null){scene=new Scene(root,1260,900);stage.setScene(scene);scene.addEventFilter(KeyEvent.KEY_PRESSED,this::shortcut);}else scene.setRoot(root);
        scene.getStylesheets().setAll(Objects.requireNonNull(getClass().getResource("/org/quranreader/app.css")).toExternalForm());
        stage.setTitle(i18n.text("app"));if(tray!=null)tray.tooltip(i18n.text("app"));applyTheme();syncing=false;
        showReader();refreshHistory();refreshReciters();tabs.getSelectionModel().select(selectedTab);
        // The page joins the window only once the tabs are laid out.
        if(selectedTab==0)Platform.runLater(reader::focusText);
    }

    private void openTafsir(int surah,int ayah) {
        if(tafsir==null) {
            var error=new Alert(Alert.AlertType.ERROR,i18n.text("tafsirUnavailable"));
            LayoutSupport.theme(error,stage.getScene());error.setHeaderText(i18n.text("tafsir"));error.showAndWait();return;
        }
        var pane=new TafsirPane(i18n,tafsir,quran.surah(surah),ayah,numberPreference("fontSize",32,22,48),value -> {
            reader.selectAyah(value);store.reading(surah,value,false);
        },url -> getHostServices().showDocument(url));
        LayoutSupport.window(stage.getScene(),i18n,i18n.text("tafsirTitle"),pane,850,760).showAndWait();
    }

    private VBox sidebar() {
        Label heading=new Label(i18n.text("surahs"));heading.getStyleClass().add("section-title");
        TextField search=new TextField();surahSearch=search;search.setPromptText(i18n.text("search"));search.setId("surah-search");
        surahs=new ListView<>();surahs.setId("surah-list");surahs.setFixedCellSize(46);
        var filtered=new FilteredList<>(FXCollections.observableArrayList(quran.surahs()));
        surahs.setItems(filtered);surahs.setPlaceholder(new Label(i18n.text("noMatches")));
        surahs.setCellFactory(view -> new ListCell<>(){
            @Override protected void updateItem(QuranText.Surah s,boolean empty){
                super.updateItem(s,empty);
                boolean local=!empty&&s!=null&&selectedRecitation!=null&&downloads.containsKey(selectedRecitation.code()+":"+s.number())
                        &&downloads.get(selectedRecitation.code()+":"+s.number()).ready();
                setText(empty||s==null?null:s.number()+"  "+s.name(i18n.arabic())+(local?"  ✓":""));
                setTooltip(local?new Tooltip(i18n.text("ready")):null);
            }
        });
        surahs.getSelectionModel().select(quran.surah(selectedSurah));
        search.textProperty().addListener((o,old,value) -> {
            syncing=true;surahs.getSelectionModel().clearSelection();
            String query=normalize(value);
            filtered.setPredicate(s -> normalize(s.number()+" "+s.arabic()+" "+s.english()).contains(query));
            if(filtered.contains(quran.surah(selectedSurah)))surahs.getSelectionModel().select(quran.surah(selectedSurah));
            syncing=false;
        });
        surahs.getSelectionModel().selectedItemProperty().addListener((o,old,value) -> {
            if(value!=null&&!syncing)selectSurah(value.number(),false);
        });
        VBox panel=new VBox(12,heading,search,surahs);panel.setPrefWidth(245);panel.setMinWidth(210);
        panel.getStyleClass().add("sidebar");VBox.setVgrow(surahs,Priority.ALWAYS);
        return panel;
    }

    private Node historyPane(){
        listeningList=new ListView<>();listeningList.setPlaceholder(new Label(i18n.text("listenNone")));
        listeningList.setCellFactory(v -> new ListCell<>(){
            @Override protected void updateItem(Store.Progress p,boolean empty){
                super.updateItem(p,empty);setWrapText(true);
                if(empty||p==null){setText(null);return;}
                String name=catalogue.stream().filter(r -> r.code().equals(p.code())).findFirst().map(QuranReaderApp.this::recitationName).orElse(p.code());
                int percent=p.duration()>0?(int)Math.min(100,p.heard()/p.duration()*100):0;
                setText(quran.surah(p.surah()).name(i18n.arabic())+" · "+name+"\n"+
                        i18n.text(p.complete()?"completed":"inProgress")+" · "+i18n.text("heard",percent)+" · "+
                        i18n.text("lastPosition",ReaderPane.formatTime(p.position()))+"\n"+date(p.updated()));
            }
        });
        listeningList.setOnMouseClicked(e -> {if(e.getClickCount()==2){
            var p=listeningList.getSelectionModel().getSelectedItem();if(p==null)return;
            catalogue.stream().filter(r -> r.code().equals(p.code())).findFirst().ifPresent(r -> {
                chooseRecitation(r,false);selectSurah(p.surah(),false);tabs.getSelectionModel().select(0);
            });
        }});
        readingList=new ListView<>();readingList.setPlaceholder(new Label(i18n.text("noHistory")));
        readingList.setCellFactory(v -> new ListCell<>(){
            @Override protected void updateItem(Store.Reading r,boolean empty){
                super.updateItem(r,empty);
                setText(empty||r==null?null:quran.surah(r.surah()).name(i18n.arabic())+" · "+i18n.text("ayah",r.ayah())+
                        " · "+i18n.text(r.complete()?"readDone":"inProgress")+"\n"+date(r.updated()));
            }
        });
        readingList.setOnMouseClicked(e -> {if(e.getClickCount()==2){
            var r=readingList.getSelectionModel().getSelectedItem();if(r!=null){selectSurah(r.surah(),false);reader.selectAyah(r.ayah());tabs.getSelectionModel().select(0);}
        }});
        VBox content=new VBox(12,label("listeningHistory"),listeningList,label("readingHistory"),readingList);
        content.setPadding(new Insets(20));VBox.setVgrow(listeningList,Priority.ALWAYS);VBox.setVgrow(readingList,Priority.ALWAYS);
        return content;
    }
    private Node bookmarksPane(){
        bookmarkList=new ListView<>();bookmarkList.setPlaceholder(new Label(i18n.text("noBookmarks")));
        bookmarkList.setCellFactory(v -> {
            var passage=new PassageView(true);
            return new WrappedCell<>(bookmarkList,passage){
                @Override protected void show(Store.Bookmark b){
                    passage.show(quran.surah(b.surah()).verses().get(b.ayah()-1).text(),
                            quran.surah(b.surah()).name(i18n.arabic())+" · "+i18n.text("ayah",b.ayah()),true);
                }
            };
        });
        bookmarkList.setOnMouseClicked(e -> {if(e.getClickCount()==2){
            var b=bookmarkList.getSelectionModel().getSelectedItem();if(b!=null){
                store.reading(b.surah(),b.ayah(),false);selectSurah(b.surah(),false);reader.selectAyah(b.ayah());tabs.getSelectionModel().select(0);
            }
        }});
        VBox box=new VBox(12,label("bookmarks"),bookmarkList);box.setPadding(new Insets(20));VBox.setVgrow(bookmarkList,Priority.ALWAYS);
        return box;
    }
    private Node settingsPane(){
        ComboBox<String> quality=new ComboBox<>();quality.getItems().addAll("compact","original");
        quality.setConverter(new StringConverter<>(){public String toString(String s){return i18n.text(s);}public String fromString(String s){return s;}});
        quality.setValue(store.getPreference("quality","compact"));quality.setOnAction(e -> store.setPreference("quality",quality.getValue()));
        CheckBox next=new CheckBox(i18n.text("autoNext"));next.setSelected(Boolean.parseBoolean(store.getPreference("autoNext","false")));
        next.setOnAction(e -> store.setPreference("autoNext",Boolean.toString(next.isSelected())));
        CheckBox startupChoice=new CheckBox(i18n.text("startWithWindows"));startupChoice.setId("start-with-windows");
        startupChoice.selectedProperty().bindBidirectional(startWithWindows);startupChoice.setDisable(!startup.supported());
        CheckBox runningChoice=new CheckBox(i18n.text("keepRunning"));runningChoice.setId("keep-running");
        runningChoice.selectedProperty().bindBidirectional(keepRunning);
        Slider font=new Slider(22,48,numberPreference("fontSize",32,22,48));font.setShowTickLabels(true);font.setMajorTickUnit(6);font.setBlockIncrement(2);
        fontSlider=font;font.setId("font-size");
        Runnable saveFont=() -> store.setPreference("fontSize",Double.toString(font.getValue()));
        font.valueProperty().addListener((o,old,value) -> {
            reader.fontSize(Math.rint(value.doubleValue()));if(!font.isValueChanging())saveFont.run();
        });
        // A drag passes through many sizes; only the final one is worth writing to disk.
        font.valueChangingProperty().addListener((o,old,changing) -> {if(!changing)saveFont.run();});
        Button folder=button("openFolder",() -> getHostServices().showDocument(paths.audio().toUri().toString()));
        Label storage=new Label(paths.audio().toString());storage.setWrapText(true);storage.getStyleClass().add("muted");
        Label credits=new Label(i18n.text("creditsText"));credits.setWrapText(true);
        Hyperlink tanzil=new Hyperlink(i18n.text("textSource"));tanzil.setOnAction(e -> getHostServices().showDocument("https://tanzil.net/docs/text_license"));
        Hyperlink mp3=new Hyperlink(i18n.text("audioSource"));mp3.setOnAction(e -> getHostServices().showDocument("https://www.mp3quran.net"));
        Label tafsirCredit=new Label(i18n.text("tafsirTitle")+"\n"+i18n.text("tafsirAttribution",TafsirText.VERSION));tafsirCredit.setWrapText(true);
        Hyperlink tafsirSource=new Hyperlink(i18n.text("tafsirTerms"));tafsirSource.setOnAction(e -> getHostServices().showDocument(TafsirText.TERMS));
        Button license=button("fontLicense",() -> {
            try(var input=getClass().getResourceAsStream("/licenses/Amiri-OFL.txt")){
                var area=new TextArea(new String(Objects.requireNonNull(input).readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
                area.setEditable(false);area.setWrapText(true);
                LayoutSupport.window(stage.getScene(),i18n,i18n.text("fontLicense"),area,650,520).showAndWait();
            }catch(IOException e){message("loadError");}
        });
        updatesPane=new UpdatesPane(i18n,updates,() -> {
            if(confirm(i18n.text("updatesInstallConfirm")))updates.install(file -> {
                try { savePosition(); feedback.flush(); new ProcessBuilder(file.toString()).start(); Platform.exit(); }
                catch(IOException failure) { throw new UncheckedIOException(failure); }
            });
        });
        VBox box=new VBox(14,updatesPane,new Separator(),label("quality"),quality,wrapped("qualityNote"),new Separator(),label("fontSize"),font,next,new Separator(),label("windows"),startupChoice,runningChoice,wrapped(startup.supported()?"windowsHelp":"windowsUnpackaged"),new Separator(),label("shortcuts"),wrapped("shortcutsHelp"),new Separator(),
                label("storage"),storage,folder,wrapped("privacy"),new Separator(),suggestions,new Separator(),label("credits"),credits,tanzil,mp3,license,tafsirCredit,tafsirSource);
        box.setPadding(new Insets(18));box.setMaxWidth(850);
        ScrollPane scroll=LayoutSupport.scrollForm(box);scroll.setId("settings-pane");return scroll;
    }

    private void chooseRecitation(Recitation recitation,boolean localOnly){
        savePosition();selectedRecitation=recitation;store.setPreference("recitation",recitation.code());
        int number=localOnly?LocalRecitations.startingSurah(recitation.code(),selectedSurah,downloads.values(),store.history()):selectedSurah;
        library.recitation(recitation);refreshReciters();surahs.refresh();
        selectSurah(number,false);
        if(localOnly)tabs.getSelectionModel().select(0);
    }
    private void refreshReciters(){
        if(reciters==null)return;
        reciters.update(catalogue,downloads.values(),selectedRecitation);
        reciterChoice.setText((selectedRecitation==null?i18n.text("reciterOptions"):recitationName(selectedRecitation))+"  ▾");
    }
    private void connection(String key){connection=key;if(reciters!=null)reciters.status(i18n.text(key));}

    private void shortcut(KeyEvent e){
        if(e.getCode()==KeyCode.SPACE&&!e.isShortcutDown()&&!e.isAltDown()){
            // Space keeps its normal meaning in text fields and on focused controls.
            var focus=stage.getScene().getFocusOwner();
            if(focus instanceof TextInputControl||focus instanceof ButtonBase||focus instanceof ComboBoxBase<?>
                    ||focus instanceof Spinner<?>||focus instanceof TitledPane||focus!=null&&focus.getStyleClass().contains("title"))return;
            if(player.stateProperty().get()==SurahPlayer.State.EMPTY)message("downloadToPlay");else reader.togglePlayback();
            e.consume();return;
        }
        if(!e.isShortcutDown()||e.isAltDown())return;
        boolean larger=e.getCode()==KeyCode.ADD||e.getCode()==KeyCode.PLUS||e.getCode()==KeyCode.EQUALS||character(e,"+");
        boolean smaller=e.getCode()==KeyCode.SUBTRACT||e.getCode()==KeyCode.MINUS||character(e,"-");
        if(larger||smaller)zoomText(larger?1:-1);
        else if(e.getCode()==KeyCode.F){
            if(tabs.getSelectionModel().getSelectedIndex()==1)library.focusSearch();
            else {
                if(tabs.getSelectionModel().getSelectedIndex()>=4)tabs.getSelectionModel().select(0);
                surahSearch.requestFocus();surahSearch.selectAll();
            }
        }
        else if(e.getCode()==KeyCode.D&&tabs.getSelectionModel().getSelectedIndex()==0)reader.toggleBookmark();
        else return;
        e.consume();
    }
    /** Keyboard layouts such as AZERTY place these symbols on digit keys. */
    private static boolean character(KeyEvent e,String symbol){
        return new KeyCharacterCombination(symbol,KeyCombination.SHORTCUT_DOWN,KeyCombination.SHIFT_ANY).match(e);
    }
    private void zoomText(int direction){
        fontSlider.setValue(Math.clamp(Math.rint(fontSlider.getValue())+direction*2,fontSlider.getMin(),fontSlider.getMax()));
    }

    private void openWindow(){
        if(!stage.isShowing())stage.show();
        stage.setIconified(false);
        // Windows may refuse to bring another program's window forward; this raises it regardless.
        stage.setAlwaysOnTop(true);stage.toFront();stage.requestFocus();stage.setAlwaysOnTop(false);
    }
    private void openAdhkar(){
        openWindow();tabs.getSelectionModel().select(5);duasPane.open(duas.adhkar().nearest());
    }
    private void closeWindow(){
        if(!keepRunning.get()||tray==null||!tray.available()){Platform.exit();return;}
        savePosition();stage.hide();
        if(!Boolean.parseBoolean(store.getPreference("trayExplained","false"))){
            store.setPreference("trayExplained","true");tray.notify(i18n.text("app"),i18n.text("trayRunning"));
        }
    }
    private List<MenuItem> trayMenu(){
        var items=new ArrayList<MenuItem>();
        items.add(menuItem("trayOpen",this::openWindow));items.add(new SeparatorMenuItem());
        var state=player.stateProperty().get();boolean playing=state==SurahPlayer.State.PLAYING;
        var current=new MenuItem(quran.surah(selectedSurah).name(i18n.arabic())
                +(selectedRecitation==null?"":" · "+selectedRecitation.name(i18n.arabic())));
        current.setDisable(true);items.add(current);
        var play=menuItem(playing?"pause":"play",reader::togglePlayback);
        play.setDisable(state==SurahPlayer.State.EMPTY||state==SurahPlayer.State.LOADING);items.add(play);
        var previous=menuItem("previous",() -> selectSurah(selectedSurah-1,playing));previous.setDisable(selectedSurah==1);
        var next=menuItem("next",() -> selectSurah(selectedSurah+1,playing));next.setDisable(selectedSurah==114);
        items.add(previous);items.add(next);
        if(duas!=null){
            var saved=duas.library().state();
            var reminders=new CheckMenuItem(i18n.text("duas"));reminders.setSelected(saved.enabled());
            reminders.setOnAction(e -> remind(reminders.isSelected(),saved.intervalMinutes()));
            var every=new Menu(i18n.text("trayEvery"));var choices=new ToggleGroup();
            for(int minutes:new TreeSet<>(List.of(5,15,30,60,120,saved.intervalMinutes()))){
                var choice=new RadioMenuItem(i18n.text("trayMinutes",minutes));choice.setToggleGroup(choices);
                choice.setSelected(minutes==saved.intervalMinutes());
                choice.setOnAction(e -> remind(duas.library().state().enabled(),minutes));every.getItems().add(choice);
            }
            var show=menuItem("trayDuaNow",duas::showNext);show.setDisable(saved.entries().isEmpty()&&duas.adhkar().current().isEmpty());
            var read=menuItem(duas.adhkar().nearest()==Adhkar.Period.MORNING?"adhkarMorning":"adhkarEvening",this::openAdhkar);
            items.addAll(List.of(new SeparatorMenuItem(),read,reminders,every,show));
        }
        var start=new CheckMenuItem(i18n.text("trayStartup"));start.setSelected(startWithWindows.get());
        start.setDisable(!startup.supported());start.setOnAction(e -> startWithWindows.set(start.isSelected()));
        var keep=new CheckMenuItem(i18n.text("trayKeep"));keep.setSelected(keepRunning.get());
        keep.setOnAction(e -> keepRunning.set(keep.isSelected()));
        items.addAll(List.of(new SeparatorMenuItem(),start,keep,new SeparatorMenuItem(),menuItem("trayQuit",Platform::exit)));
        return items;
    }
    private MenuItem menuItem(String key,Runnable action){var item=new MenuItem(i18n.text(key));item.setOnAction(e -> action.run());return item;}
    private void remind(boolean enabled,int minutes){
        try {duas.remind(enabled,minutes);} catch(RuntimeException e){message("saveError");}
        if(duasPane!=null)duasPane.settingsChanged();
    }
    /** Windows holds this setting, so it stays correct when changed elsewhere. */
    private void loadStartup(){
        startWithWindows.addListener((o,old,value) -> {
            if(startupLoading)return;
            io.submit(() -> {
                try {startup.set(value);}
                catch(IOException e){e.printStackTrace();fx(() -> {showStartup(!value);message("startupError");});}
            });
        });
        if(startup.supported())io.submit(() -> {
            try {boolean enabled=startup.enabled();fx(() -> showStartup(enabled));} catch(IOException e){e.printStackTrace();}
        });
    }
    private void showStartup(boolean enabled){startupLoading=true;startWithWindows.set(enabled);startupLoading=false;}

    private void restoreWindow(){
        try {
            var saved=Arrays.stream(store.getPreference("window","").split(",")).mapToDouble(Double::parseDouble).toArray();
            var screens=saved.length==4?Screen.getScreensForRectangle(saved[0],saved[1],saved[2],saved[3]):List.<Screen>of();
            if(!screens.isEmpty()){
                // The saved monitor may now be smaller, or arranged differently.
                var area=screens.getFirst().getVisualBounds();
                double width=Math.clamp(saved[2],Math.min(900,area.getWidth()),area.getWidth());
                double height=Math.clamp(saved[3],Math.min(600,area.getHeight()),area.getHeight());
                stage.setWidth(width);stage.setHeight(height);
                stage.setX(Math.clamp(saved[0],area.getMinX(),area.getMaxX()-width));
                stage.setY(Math.clamp(saved[1],area.getMinY(),area.getMaxY()-height));
            }
        } catch(NumberFormatException ignored){} // First start, or an unreadable preference: use the default size.
        stage.setMaximized(Boolean.parseBoolean(store.getPreference("windowMaximized","false")));
        // Bounds and the maximized flag change separately, so record only once both have settled.
        var settled=new PauseTransition(Duration.millis(300));
        settled.setOnFinished(e -> {
            if(!stage.isMaximized()&&!stage.isIconified()&&stage.isShowing())
                windowBounds=new Rectangle2D(stage.getX(),stage.getY(),stage.getWidth(),stage.getHeight());
        });
        for(var property:List.of(stage.xProperty(),stage.yProperty(),stage.widthProperty(),stage.heightProperty()))
            property.addListener((o,old,value) -> settled.playFromStart());
    }
    private void saveWindow(){
        if(store==null||stage==null)return;
        try {
            if(windowBounds!=null)store.setPreference("window",windowBounds.getMinX()+","+windowBounds.getMinY()+","+windowBounds.getWidth()+","+windowBounds.getHeight());
            store.setPreference("windowMaximized",Boolean.toString(stage.isMaximized()));
        } catch(RuntimeException e){e.printStackTrace();}
    }
    private void selectSurah(int number,boolean autoplay){
        savePosition();selectedSurah=number;store.setPreference("surah",Integer.toString(number));
        syncing=true;if(surahs.getItems().contains(quran.surah(number))){surahs.getSelectionModel().select(quran.surah(number));surahs.scrollTo(quran.surah(number));}syncing=false;
        prepareSelection(autoplay);
    }
    private void prepareSelection(boolean autoplay){
        long generation=++selectionGeneration;
        if(selectionRequest!=null)selectionRequest.cancel(true);
        player.load(null,Timings.EMPTY,0);playingCode=null;played=false;
        showReader();
        if(selectedRecitation==null){message("selectReciter");return;}
        Recitation recitation=selectedRecitation;int number=selectedSurah;
        Download entry=downloads.get(recitation.code()+":"+number);
        if(entry==null||!entry.ready()){message("welcome");return;}
        message("checking");
        selectionRequest=io.submit(() -> {
            try {
                Path audio=manager.resolve(entry.path());
                if(!Files.isRegularFile(audio)||Files.size(audio)!=entry.bytes()||
                        !ResumableTransfer.hash(audio).equals(entry.hash()))throw new IOException("Downloaded audio failed verification.");
                Timings timestamps=entry.timingsJson().isBlank()?Timings.EMPTY:Mp3QuranClient.JSON.fromJson(entry.timingsJson(),Timings.class);
                var previous=store.progress(recitation.code(),number);
                double resume=previous.map(Store.Progress::position).orElse(0d);
                double knownDuration=previous.map(Store.Progress::duration).orElse(0d);
                fx(() -> {
                    if(generation!=selectionGeneration)return;
                    playingCode=recitation.code();playingSurah=number;
                    player.load(audio,timestamps,resume,knownDuration);reader.refresh();message("welcome");
                    if(autoplay)player.play();
                });
            }catch(Exception e){
                if(Thread.currentThread().isInterrupted())return;
                fx(() -> {
                    if(generation!=selectionGeneration)return;
                    var failed=new Download(entry.code(),entry.surah(),entry.quality(),"failed",entry.bytes(),entry.total(),
                            entry.path(),entry.hash(),e.getMessage(),entry.timingsJson());
                    store.download(failed);downloads.put(failed.key(),failed);library.refresh();refreshReciters();surahs.refresh();showDownload();message("missingFile");
                });
            }
        });
    }
    private void showReader(){
        if(reader==null)return;
        int ayah=store.readings().stream().filter(r -> r.surah()==selectedSurah).findFirst().map(Store.Reading::ayah).orElse(1);
        reader.show(quran.surah(selectedSurah),selectedRecitation==null?null:recitationName(selectedRecitation),ayah);
        showDownload();
    }
    private void showDownload(){
        if(reader==null)return;
        reader.download(selectedRecitation!=null&&selectedRecitation.surahs().contains(selectedSurah),
                selectedRecitation==null?null:downloads.get(selectedRecitation.code()+":"+selectedSurah));
    }
    private void enqueue(int number){
        if(selectedRecitation==null){message("selectReciter");return;}
        manager.enqueue(selectedRecitation,number,store.getPreference("quality","compact"));
    }
    private void removeDownload(int number){
        if(selectedRecitation==null||!confirm(i18n.text("removeConfirm")))return;
        if(number==selectedSurah){savePosition();++selectionGeneration;if(selectionRequest!=null)selectionRequest.cancel(true);player.load(null,Timings.EMPTY,0);playingCode=null;}
        manager.remove(selectedRecitation.code(),number);
    }
    private void onDownload(Download d){
        Download previous=downloads.get(d.key());
        if(d.status().equals("removed"))downloads.remove(d.key());else downloads.put(d.key(),d);
        // Stored files change rarely; ordinary progress only touches the row concerned.
        if(d.ready()||previous!=null&&previous.ready()||d.status().equals("removed")){
            if(library!=null)library.refresh();
            refreshReciters();if(surahs!=null)surahs.refresh();
        }else if(library!=null)library.progress(d);
        if(selectedRecitation!=null&&d.code().equals(selectedRecitation.code())&&d.surah()==selectedSurah)showDownload();
        if(d.ready()&&selectedRecitation!=null&&d.code().equals(selectedRecitation.code())&&d.surah()==selectedSurah)prepareSelection(false);
        if(d.status().equals("failed"))message("downloadError");
    }
    private void savePosition(){
        if(store==null||player==null||playingCode==null||!played)return;
        String code=playingCode;int number=playingSurah;double position=player.positionProperty().get(),duration=player.durationProperty().get();
        var heard=player.coverage().drain();
        // Ordered writes avoid an older periodic snapshot overwriting a later pause/exit position.
        try {store.saveProgress(code,number,position,duration,heard);}
        catch(RuntimeException e){if(!closing)message("saveError");e.printStackTrace();}
    }
    private void loadCachedCatalogue(){
        try{
            var type=new TypeToken<List<Recitation>>(){}.getType();
            List<Recitation> cached=Mp3QuranClient.JSON.fromJson(store.getPreference("catalogue","[]"),type);
            catalogue=cached==null?List.of():List.copyOf(cached);
        }catch(RuntimeException e){catalogue=List.of();}
    }
    private void refreshCatalogue(){
        if(api==null||closing)return;
        if(catalogueRequest!=null&&!catalogueRequest.isDone())return;
        connection("connecting");
        catalogueRequest=io.submit(() -> {
            try{
                var result=api.catalogue(true);
                fx(() -> {
                    catalogue=LocalRecitations.merge(result,catalogue,downloads.values());
                    store.setPreference("catalogue",Mp3QuranClient.JSON.toJson(catalogue));
                    if(selectedRecitation==null){
                        String saved=store.getPreference("recitation","mahmoud-husary/r1");
                        selectedRecitation=result.stream().filter(r -> r.code().equals(saved)).findFirst().orElse(result.getFirst());
                        prepareSelection(false);
                    }else{
                        String code=selectedRecitation.code();
                        selectedRecitation=result.stream().filter(r -> r.code().equals(code)).findFirst().orElse(selectedRecitation);
                    }
                    refreshReciters();library.recitation(selectedRecitation);showDownload();connection("online");
                });
            }catch(Exception e){
                if(Thread.currentThread().isInterrupted())return;
                fx(() -> connection(catalogue.isEmpty()?"noCatalogue":"cached"));
            }
        });
    }
    private void refreshHistory(){
        if(listeningList!=null)listeningList.getItems().setAll(store.history());
        if(readingList!=null)readingList.getItems().setAll(store.readings());
        if(bookmarkList!=null)bookmarkList.getItems().setAll(store.bookmarks());
    }
    private boolean isDark(){return "dark".equals(store.getPreference("theme","light"));}
    private void applyTheme(){root.getStyleClass().remove("dark");if(isDark())root.getStyleClass().add("dark");}
    private Button button(String key,Runnable action){Button b=new Button(i18n.text(key));b.setOnAction(e -> action.run());return b;}
    private Label label(String key){Label l=new Label(i18n.text(key));l.getStyleClass().add("section-title");return l;}
    private Label wrapped(String key){Label l=new Label(i18n.text(key));l.setWrapText(true);l.getStyleClass().add("muted");return l;}
    private Tab tab(String key,Node content){var tab=new Tab(i18n.text(key),content);tab.setUserData(key);return tab;}
    private String recitationName(Recitation r){return r.name(i18n.arabic())+" · "+i18n.text(r.style());}
    private String date(long time){return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(i18n.locale()).format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()));}
    private void message(String key){if(notice!=null)notice.setText(i18n.text(key));}
    private void fx(Runnable work){Platform.runLater(() -> {if(!closing)work.run();});}
    private boolean confirm(String message){
        Alert dialog=new Alert(Alert.AlertType.CONFIRMATION);LayoutSupport.theme(dialog,stage.getScene());
        dialog.setTitle(i18n.text("confirm"));dialog.setHeaderText(null);dialog.setContentText(message);
        var yes=new ButtonType(i18n.text("ok"),ButtonBar.ButtonData.OK_DONE);
        var no=new ButtonType(i18n.text("cancel"),ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getButtonTypes().setAll(yes,no);
        return dialog.showAndWait().orElse(no)==yes;
    }
    private double numberPreference(String key,double fallback,double min,double max){
        try{double v=Double.parseDouble(store.getPreference(key,Double.toString(fallback)));return Double.isFinite(v)?Math.clamp(v,min,max):fallback;}
        catch(NumberFormatException e){return fallback;}
    }
    private static String normalize(String value){return I18n.normalize(value);}
    @Override public void stop(){
        closing=true;
        if(tray!=null)tray.close();
        if(duasPane!=null)duasPane.close();
        if(duas!=null)duas.close();
        if(autosave!=null)autosave.stop();
        if(catalogueRequest!=null)catalogueRequest.cancel(true);
        if(selectionRequest!=null)selectionRequest.cancel(true);
        if(suggestions!=null)suggestions.close();
        if(feedback!=null)feedback.close();
        if(updates!=null)updates.close();
        if(updatesPane!=null)updatesPane.close();
        savePosition();saveWindow();
        if(player!=null)player.close();
        if(manager!=null)manager.close();
        io.shutdownNow();
        try{io.awaitTermination(5,TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}
        try{if(store!=null)store.close();}catch(Exception e){e.printStackTrace();}
        try{if(appLock!=null)appLock.release();if(lockChannel!=null)lockChannel.close();}catch(IOException e){e.printStackTrace();}
    }
}
