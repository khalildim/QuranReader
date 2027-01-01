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
    /** The page on show, by name; both designs follow and change it. */
    private StringProperty page=new SimpleStringProperty("read");
    private ReaderView reader;
    private DownloadsView library;
    /** Only in the mushaf design. */
    private MushafShell shell;
    private LibraryPage saved;
    private ReciterPicker reciters;
    /** The list opened from the player bar of the mushaf design; the other one belongs to the recitations page. */
    private ReciterPicker quickReciters;
    private Button reciterChoice;
    /** The small player at the edge of the screen; it outlives the pages when language or design change. */
    private PlayerWidget widget;
    private ReciterPicker widgetReciters;
    private final BooleanProperty widgetShown=new SimpleBooleanProperty();
    private final PauseTransition widgetSave=new PauseTransition(Duration.millis(500));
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
    private SnapshotWriter adhkarWrites;
    private AdhkarPages duasPane;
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
            for(var face:QuranFont.CHOICES)face.font(32);
            // Only for titles, which fall back to the system's type without it.
            try(var font=getClass().getResourceAsStream("/fonts/ReaderKufi.ttf")){if(font!=null)Font.loadFont(font,20);}
            i18n=new I18n(store.getPreference("language","ar"));
            api=new Mp3QuranClient(store);player=new SurahPlayer();
            feedback=new FeedbackController(store,new FeedbackClient(AppInfo.feedbackKey(),AppInfo.version()),io);
            updates=new UpdateController(store,paths,io);
            try {
                var duaLibrary=new DuaLibrary(store,quran);
                var popup=new DesktopDuaPopup(failure->fx(()->{if(duas!=null)duas.failed();}),
                        ()->!Platform.getPreferences().isReducedMotion(),this::fx);
                adhkarWrites=new SnapshotWriter(snapshot->store.setPreference(Adhkar.KEY,snapshot),
                        failure->{failure.printStackTrace();fx(()->{if(duas!=null)duas.saveFailed();});});
                duas=new DuaController(duaLibrary,new Adhkar(store,quran,adhkarWrites),popup,DuaController.timer(),()->i18n,this::isDark,this::isMushaf);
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
            loadWidget();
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
            if(widgetShown.get())widget.show();
            if(!background)stage.show();
            surahs.scrollTo(Math.max(0,selectedSurah-3));
            prepareSelection(false);
            refreshCatalogue();
            updates.start();
            if(duas!=null)duas.start();
            autosave=new Timeline(new KeyFrame(Duration.seconds(5),e -> {savePosition();if(duas!=null)duas.checkDay();}));
            autosave.setCycleCount(Timeline.INDEFINITE);autosave.play();
        } catch(Exception e) {
            e.printStackTrace();
            Alert alert=new Alert(Alert.AlertType.ERROR,e.getMessage());
            alert.setHeaderText("Quran Reader / قارئ القرآن");alert.showAndWait();Platform.exit();
        }
    }

    private static final List<String> CLASSIC_PAGES=List.of("read","library","history","bookmarks","settings","duas");
    private void buildScene() {
        String selected=page.get();page=new SimpleStringProperty(selected);
        if(suggestions!=null)suggestions.close();
        if(updatesPane!=null)updatesPane.close();
        if(duasPane!=null){duasPane.close();duasPane=null;}
        quickReciters=null;listeningList=null;readingList=null;bookmarkList=null;saved=null;shell=null;notice=null;
        syncing=true;
        root=new BorderPane();root.getStyleClass().add("app-root");
        root.setNodeOrientation(i18n.arabic()?NodeOrientation.RIGHT_TO_LEFT:NodeOrientation.LEFT_TO_RIGHT);
        reciters=new ReciterPicker(i18n,this::recitationName,(chosen,localOnly) -> {
            if(reciterDialog!=null)reciterDialog.close();
            if(localOnly||!chosen.equals(selectedRecitation))chooseRecitation(chosen,localOnly);
        },this::refreshCatalogue);
        if(catalogue.isEmpty())connection="noCatalogue";
        reciters.status(i18n.text(connection));
        reciterChoice=new Button();reciterChoice.setId("reciter-options");reciterChoice.setMinWidth(0);
        reciterChoice.setTooltip(new Tooltip(i18n.text("reciterOptions")));
        suggestions=new SuggestionsPane(i18n,feedback);
        if(isMushaf())buildMushaf();else buildClassic();
        applyQuranFont();
        page.addListener((o,old,value) -> {if(value.equals("history")||value.equals("bookmarks")){savePosition();refreshHistory();}});
        Scene scene=stage.getScene();
        if(scene==null){scene=new Scene(root,1260,900);stage.setScene(scene);scene.addEventFilter(KeyEvent.KEY_PRESSED,this::shortcut);}else scene.setRoot(root);
        var styles=new ArrayList<>(List.of(stylesheet("app.css")));if(isMushaf())styles.add(stylesheet("mushaf.css"));
        scene.getStylesheets().setAll(styles);
        stage.setTitle(i18n.text("app"));if(tray!=null)tray.tooltip(i18n.text("app"));applyTheme();syncing=false;
        widgetLook();showReader();refreshHistory();refreshReciters();
        // The page joins the window only once it is laid out.
        if(page.get().equals("read"))Platform.runLater(reader::focusText);
    }
    private String stylesheet(String name){return Objects.requireNonNull(getClass().getResource("/org/quranreader/"+name)).toExternalForm();}
    private QuranFont quranFont(){return QuranFont.fromId(store.getPreference("quranFont",QuranFont.DEFAULT.id()));}
    private void applyQuranFont() {
        reader.fontFace(quranFont());
    }

    private void buildClassic() {
        Label brand=new Label(i18n.text("app"));brand.getStyleClass().add("brand");
        Label tagline=new Label(i18n.text("tagline"));tagline.getStyleClass().add("muted");
        Region space=new Region();HBox.setHgrow(space,Priority.ALWAYS);
        Button language=new Button(i18n.arabic()?"English":"العربية");language.setId("language");language.setOnAction(e -> switchLanguage());
        Button theme=new Button(i18n.text(isDark()?"light":"dark"));theme.setId("theme");
        theme.setOnAction(e -> {switchTheme();theme.setText(i18n.text(isDark()?"light":"dark"));});
        HBox brandRow=new HBox(14,new VBox(4,brand,tagline),space,updateNotice(),theme,language);brandRow.setAlignment(Pos.CENTER_LEFT);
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
        var classicReader=new ReaderPane(i18n,player,new ReaderActions(),numberPreference("fontSize",32,22,48),
                Boolean.parseBoolean(store.getPreference("follow","true")),numberPreference("speed",1,.5,2));
        var classicLibrary=new DownloadsPane(i18n,quran,downloads,new DownloadActions());
        reader=classicReader;library=classicLibrary;library.recitation(selectedRecitation);
        var tabs=new TabPane();tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getTabs().addAll(tab("read",classicReader),tab("library",classicLibrary),tab("history",historyPane()),tab("bookmarks",bookmarksPane()),tab("settings",settingsPane()));
        if(duas!=null){var pane=new DuasPane(i18n,duas);duasPane=pane;tabs.getTabs().add(tab("duas",pane));}
        else tabs.getTabs().add(tab("duas",wrapped("duaDataError")));
        Runnable follow=() -> {
            LayoutSupport.shown(surahSidebar,!Set.of("settings","duas").contains(page.get()));
            tabs.getSelectionModel().select(CLASSIC_PAGES.indexOf(page.get()));
        };
        root.setCenter(new AdaptiveTabs(tabs,i18n));
        tabs.getSelectionModel().selectedIndexProperty().addListener((o,old,value) -> page.set(CLASSIC_PAGES.get(value.intValue())));
        page.addListener((o,old,value) -> follow.run());follow.run();
        notice=new Label(i18n.text("welcome"));notice.getStyleClass().add("notice");notice.setWrapText(true);
        notice.setMaxWidth(Double.MAX_VALUE);notice.setPadding(new Insets(6,24,6,24));root.setBottom(notice);
    }

    private void buildMushaf() {
        root.getStyleClass().add("mushaf");
        // Bookmarks and history share a page here.
        if(page.get().equals("history"))page.set("bookmarks");
        var language=new Button(i18n.arabic()?"EN":"ع");language.setId("language");
        Icons.label(language,i18n.arabic()?"English":"العربية");language.setOnAction(e -> switchLanguage());
        var theme=new Button(null,Icons.of("theme"));theme.setId("theme");Icons.label(theme,i18n.text(isDark()?"light":"dark"));
        theme.setOnAction(e -> {switchTheme();Icons.label(theme,i18n.text(isDark()?"light":"dark"));});
        var update=updateNotice();update.getStyleClass().add("gold");
        reciterChoice.getStyleClass().setAll("button","reciter-link");
        quickReciters=new ReciterPicker(i18n,this::recitationName,(chosen,localOnly) -> {
            shell.closePanel();
            if(localOnly||!chosen.equals(selectedRecitation))chooseRecitation(chosen,localOnly);
        },this::refreshCatalogue);
        quickReciters.setPadding(Insets.EMPTY);quickReciters.status(i18n.text(connection));
        var quickPanel=new StackPane(quickReciters);quickPanel.setId("reciter-panel");quickPanel.getStyleClass().addAll("mushaf-sheet","quick-panel");quickPanel.setManaged(false);
        reciterChoice.setTooltip(new Tooltip(i18n.text("chooseReciter")));reciterChoice.setOnAction(e -> {
            shell.openPanel(quickPanel,reciterChoice);Platform.runLater(quickReciters::open);
        });
        var mushaf=new MushafReader(i18n,player,new ReaderActions(),tafsir,url -> getHostServices().showDocument(url),reciterChoice,
                numberPreference("fontSize",32,22,48),Boolean.parseBoolean(store.getPreference("follow","true")),numberPreference("speed",1,.5,2));
        final class Squares extends DownloadActions implements RecitationsPage.Actions {
            public void open(int surah){selectSurah(surah,false);page.set("read");}
        }
        var recitations=new RecitationsPage(i18n,quran,downloads,this::recitationName,reciters,qualityChoice(),new Squares());
        reader=mushaf;library=recitations;library.recitation(selectedRecitation);
        saved=new LibraryPage(i18n,quran,new LibraryPage.Actions(){
            public void open(int surah,int ayah){QuranReaderApp.this.open(surah,ayah);}
            public void listen(Store.Progress progress){resumeListening(progress);}
            public void remove(Store.Bookmark b){store.toggleBookmark(b.surah(),b.ayah());refreshHistory();reader.refreshBookmarks();message("bookmarkRemoved");}
            public String reciter(String code){return reciterName(code);}
            public String date(long time){return QuranReaderApp.this.date(time);}
        });
        var pages=new LinkedHashMap<String,Node>();
        pages.put("read",mushaf.page());pages.put("library",recitations);
        if(duas!=null){var adhkar=new AdhkarPage(i18n,duas);duasPane=adhkar;pages.put("duas",adhkar);}
        else {
            var problem=new VBox(wrapped("duaDataError"));problem.getStyleClass().addAll("spread","mushaf-sheet");pages.put("duas",problem);
        }
        pages.put("bookmarks",saved);pages.put("settings",settingsPane());
        // The list opens at the reciter in use rather than at its beginning.
        page.addListener((o,old,value) -> {if(value.equals("library"))Platform.runLater(reciters::open);});
        shell=new MushafShell(i18n,page,sidebar(),pages,mushaf.bar(),update,theme,language);root.setCenter(shell);
    }

    private void loadWidget() {
        widget=new PlayerWidget(player,quran.surahs(),new PlayerWidget.Actions(){
            public void toggle(){reader.togglePlayback();}
            public void download(){enqueue(selectedSurah);}
            public void surah(int number){if(number!=selectedSurah)selectSurah(number,playing());}
        });
        widget.restore(store.getPreference("widgetPlace",""));
        widget.idleProperty().set(numberPreference("widgetIdle",.45,PlayerWidget.FAINTEST,1));
        widget.foldedProperty().set(Boolean.parseBoolean(store.getPreference("widgetFolded","false")));
        widgetShown.set(Boolean.parseBoolean(store.getPreference("widget","false")));
        widgetShown.addListener((o,old,value) -> {
            store.setPreference("widget",value.toString());
            if(!value){widget.hide();return;}
            widget.show();
            // Turning it on must not take the keyboard away from the window in use.
            if(stage.isShowing()&&!stage.isIconified())stage.requestFocus();
        });
        // Sliders and dragging pass through many values; only where they stop is worth writing to disk.
        widgetSave.setOnFinished(e -> saveWidget());
        for(var property:List.<javafx.beans.value.ObservableValue<?>>of(widget.rightProperty(),widget.heightProperty(),widget.idleProperty(),widget.foldedProperty()))
            property.addListener((o,old,value) -> widgetSave.playFromStart());
    }
    private void saveWidget() {
        widgetSave.stop();
        try {
            store.setPreference("widgetPlace",widget.place());store.setPreference("widgetIdle",Double.toString(widget.idleProperty().get()));
            store.setPreference("widgetFolded",Boolean.toString(widget.foldedProperty().get()));
        } catch(RuntimeException e){e.printStackTrace();}
    }
    private void widgetLook() {
        widgetReciters=new ReciterPicker(i18n,this::recitationName,(chosen,localOnly) -> {
            widget.closePicker();
            if(localOnly||!chosen.equals(selectedRecitation))chooseRecitation(chosen,localOnly,playing());
        },this::refreshCatalogue);
        widgetReciters.status(i18n.text(connection));
        var styles=new ArrayList<>(stage.getScene().getStylesheets());styles.add(stylesheet("widget.css"));
        widget.look(i18n,styles,isMushaf(),isDark(),widgetReciters,number -> {
            var d=selectedRecitation==null?null:downloads.get(selectedRecitation.code()+":"+number);return d!=null&&d.ready();
        });
    }
    private boolean playing(){return player.stateProperty().get()==SurahPlayer.State.PLAYING;}
    private VBox widgetSettings() {
        var show=new CheckBox(i18n.text("widgetEnable"));show.setId("widget-enable");show.selectedProperty().bindBidirectional(widgetShown);
        var clear=new Slider(0,Math.round((1-PlayerWidget.FAINTEST)*100),(1-widget.idleProperty().get())*100);clear.setId("widget-transparency");
        clear.setBlockIncrement(5);clear.valueProperty().addListener((o,old,value) -> widget.idleProperty().set(1-value.doubleValue()/100));
        var sides=new ToggleGroup();var row=new HBox(24);
        for(boolean right:new boolean[]{true,false}) {
            var side=new RadioButton(i18n.text(right?"widgetRight":"widgetLeft"));side.setId(right?"widget-right":"widget-left");side.setToggleGroup(sides);
            side.setSelected(widget.rightProperty().get()==right);side.setOnAction(e -> widget.rightProperty().set(right));row.getChildren().add(side);
        }
        // Dragging the widget itself is shown here as well.
        var right=(RadioButton)row.getChildren().getFirst();var left=(RadioButton)row.getChildren().getLast();
        javafx.beans.value.ChangeListener<Boolean> follow=(o,old,value) -> (value?right:left).setSelected(true);
        row.setUserData(follow);widget.rightProperty().addListener(new javafx.beans.value.WeakChangeListener<>(follow));
        var level=new Slider(0,1,widget.heightProperty().get());level.setId("widget-height");level.setBlockIncrement(.05);
        level.valueProperty().bindBidirectional(widget.heightProperty());
        var details=new VBox(14,LayoutSupport.field(i18n.text("widgetTransparency"),clear),LayoutSupport.field(i18n.text("widgetSide"),row),
                LayoutSupport.field(i18n.text("widgetHeight"),level));
        details.disableProperty().bind(widgetShown.not());
        return new VBox(14,label("widget"),show,details,wrapped("widgetHelp"));
    }

    private void switchLanguage() {
        store.setPreference("language",i18n.arabic()?"en":"ar");
        i18n=new I18n(store.getPreference("language","ar"));buildScene();
    }
    private void switchTheme(){store.setPreference("theme",isDark()?"light":"dark");applyTheme();}
    private boolean isMushaf(){return !"classic".equals(store.getPreference("design","mushaf"));}
    private Button updateNotice() {
        Button updateNotice=new Button(i18n.text("updatesReady"));
        updateNotice.visibleProperty().bind(updates.stateProperty().isEqualTo(UpdateController.State.READY));
        updateNotice.managedProperty().bind(updateNotice.visibleProperty());
        updateNotice.setMinWidth(Region.USE_PREF_SIZE);
        updateNotice.setOnAction(e -> page.set("settings"));return updateNotice;
    }
    private final class ReaderActions implements ReaderPane.Actions {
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
    }
    private class DownloadActions implements DownloadsPane.Actions {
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
    }
    private void open(int surah,int ayah) {
        store.reading(surah,ayah,false);selectSurah(surah,false);reader.selectAyah(ayah);page.set("read");
    }
    private void resumeListening(Store.Progress p) {
        catalogue.stream().filter(r -> r.code().equals(p.code())).findFirst().ifPresent(r -> {
            chooseRecitation(r,false);selectSurah(p.surah(),false);page.set("read");
        });
    }
    private String reciterName(String code) {
        return catalogue.stream().filter(r -> r.code().equals(code)).findFirst().map(this::recitationName).orElse(code);
    }

    private void openTafsir(int surah,int ayah) {
        if(tafsir==null) {
            var error=new Alert(Alert.AlertType.ERROR,i18n.text("tafsirUnavailable"));
            LayoutSupport.theme(error,stage.getScene());error.setHeaderText(i18n.text("tafsir"));error.showAndWait();return;
        }
        var pane=new TafsirPane(i18n,tafsir,quran.surah(surah),ayah,numberPreference("fontSize",32,22,48),value -> {
            reader.selectAyah(value);store.reading(surah,value,false);
        },url -> getHostServices().showDocument(url));
        pane.fontFace(quranFont(),numberPreference("fontSize",32,22,48));
        LayoutSupport.window(stage.getScene(),i18n,i18n.text("tafsirTitle"),pane,850,760).showAndWait();
    }

    private VBox sidebar() {
        Label heading=new Label(i18n.text("surahs"));heading.getStyleClass().add("section-title");
        TextField search=new TextField();surahSearch=search;search.setPromptText(i18n.text("search"));search.setId("surah-search");
        surahs=new ListView<>();surahs.setId("surah-list");surahs.setFixedCellSize(46);boolean mushaf=isMushaf();
        var filtered=new FilteredList<>(FXCollections.observableArrayList(quran.surahs()));
        surahs.setItems(filtered);surahs.setPlaceholder(new Label(i18n.text("noMatches")));
        surahs.setCellFactory(view -> new ListCell<>(){
            private final Label number=new Label(),name=new Label(),count=new Label();
            private final HBox row=new HBox(8,number,name,count);
            {
                number.getStyleClass().add("surah-number");number.setMinWidth(30);
                name.getStyleClass().add("surah-name");name.setMinWidth(0);name.setMaxWidth(Double.MAX_VALUE);HBox.setHgrow(name,Priority.ALWAYS);
                count.getStyleClass().add("surah-count");count.setMinWidth(Region.USE_PREF_SIZE);row.setAlignment(Pos.CENTER_LEFT);
                // In a narrow window the longer English names need the whole row.
                if(mushaf&&!i18n.arabic()){count.visibleProperty().bind(surahs.widthProperty().greaterThan(225));count.managedProperty().bind(count.visibleProperty());}
            }
            @Override protected void updateItem(QuranText.Surah s,boolean empty){
                super.updateItem(s,empty);
                boolean local=!empty&&s!=null&&selectedRecitation!=null&&downloads.containsKey(selectedRecitation.code()+":"+s.number())
                        &&downloads.get(selectedRecitation.code()+":"+s.number()).ready();
                if(mushaf){
                    setText(null);setGraphic(empty||s==null?null:row);
                    if(!empty&&s!=null){
                        int ayahs=s.verses().size();number.setText(Integer.toString(s.number()));name.setText(s.name(i18n.arabic()));
                        count.setText((local?"✓ ":"")+i18n.text(ayahs<=10?"ayahCountFew":"ayahCount",ayahs));
                        setAccessibleText(s.number()+" "+name.getText()+" "+count.getText());
                    }
                }else setText(empty||s==null?null:s.number()+"  "+s.name(i18n.arabic())+(local?"  ✓":""));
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
        VBox panel=new VBox(12,heading,search,surahs);panel.setPrefWidth(245);panel.setMinWidth(mushaf?190:210);
        if(mushaf)panel.getChildren().remove(heading);
        panel.getStyleClass().add(mushaf?"mushaf-index":"sidebar");VBox.setVgrow(surahs,Priority.ALWAYS);
        return panel;
    }

    private Node historyPane(){
        listeningList=new ListView<>();listeningList.setPlaceholder(new Label(i18n.text("listenNone")));
        listeningList.setCellFactory(v -> new ListCell<>(){
            @Override protected void updateItem(Store.Progress p,boolean empty){
                super.updateItem(p,empty);setWrapText(true);
                if(empty||p==null){setText(null);return;}
                String name=reciterName(p.code());
                int percent=p.duration()>0?(int)Math.min(100,p.heard()/p.duration()*100):0;
                setText(quran.surah(p.surah()).name(i18n.arabic())+" · "+name+"\n"+
                        i18n.text(p.complete()?"completed":"inProgress")+" · "+i18n.text("heard",percent)+" · "+
                        i18n.text("lastPosition",ReaderPane.formatTime(p.position()))+"\n"+date(p.updated()));
            }
        });
        listeningList.setOnMouseClicked(e -> {if(e.getClickCount()==2){
            var p=listeningList.getSelectionModel().getSelectedItem();if(p!=null)resumeListening(p);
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
            var r=readingList.getSelectionModel().getSelectedItem();if(r!=null){selectSurah(r.surah(),false);reader.selectAyah(r.ayah());page.set("read");}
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
            var b=bookmarkList.getSelectionModel().getSelectedItem();if(b!=null)open(b.surah(),b.ayah());
        }});
        VBox box=new VBox(12,label("bookmarks"),bookmarkList);box.setPadding(new Insets(20));VBox.setVgrow(bookmarkList,Priority.ALWAYS);
        return box;
    }
    private ComboBox<String> qualityChoice(){
        ComboBox<String> quality=new ComboBox<>();quality.getItems().addAll("compact","original");quality.setAccessibleText(i18n.text("quality"));
        quality.setConverter(new StringConverter<>(){public String toString(String s){return i18n.text(s);}public String fromString(String s){return s;}});
        quality.setValue(store.getPreference("quality","compact"));quality.setOnAction(e -> store.setPreference("quality",quality.getValue()));
        return quality;
    }
    /** Switching keeps the page, the surah, playback and every setting. */
    private Node designChoice(){
        var choices=new ToggleGroup();var row=new HBox(8);
        for(String design:List.of("mushaf","classic")){
            var choice=new RadioButton(i18n.text("design."+design));choice.setId("design-"+design);choice.setToggleGroup(choices);
            choice.setSelected(design.equals("mushaf")==isMushaf());row.getChildren().add(choice);row.setSpacing(24);
            choice.setOnAction(e -> {
                if(design.equals("mushaf")==isMushaf())return;
                store.setPreference("design",design);buildScene();
            });
        }
        row.setAccessibleText(i18n.text("design"));return row;
    }
    private Node settingsPane(){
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
        var face=new ComboBox<QuranFont>();face.setId("quran-font");face.getItems().setAll(QuranFont.CHOICES);
        face.setMaxWidth(Double.MAX_VALUE);face.setValue(quranFont());face.setAccessibleText(i18n.text("quranFont"));
        face.setConverter(new javafx.util.StringConverter<>() {
            public String toString(QuranFont value){return value==null?"":i18n.text("quranFont."+value.id());}
            public QuranFont fromString(String value){return QuranFont.fromId(value);}
        });
        Label preview=new Label(quran.surah(42).verses().get(5).text());preview.setId("text-preview");
        preview.setWrapText(true);preview.setMinWidth(0);preview.setMaxWidth(Double.MAX_VALUE);
        preview.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);preview.setAlignment(Pos.CENTER_RIGHT);
        preview.setTextAlignment(javafx.scene.text.TextAlignment.RIGHT);
        Runnable previewFont=()->preview.setStyle(face.getValue().css()+"-fx-font-size: "+Math.rint(font.getValue())+"px;");
        font.valueProperty().addListener((o,old,value)->previewFont.run());previewFont.run();
        face.setOnAction(e->{
            if(face.getValue()==null)return;
            store.setPreference("quranFont",face.getValue().id());applyQuranFont();previewFont.run();
        });
        var faceTitle=label("quranFont");var faceHelp=wrapped("quranFontHelp");
        // A list with a single entry is not a choice.
        for(var node:List.of(faceTitle,face,faceHelp))LayoutSupport.shown(node,QuranFont.CHOICES.size()>1);
        Button folder=button("openFolder",() -> getHostServices().showDocument(paths.audio().toUri().toString()));
        Label storage=new Label(paths.audio().toString());storage.setWrapText(true);storage.getStyleClass().add("muted");
        Label credits=new Label(i18n.text("creditsText"));credits.setWrapText(true);
        Hyperlink tanzil=new Hyperlink(i18n.text("textSource"));tanzil.setOnAction(e -> getHostServices().showDocument("https://tanzil.net/docs/text_license"));
        Hyperlink mp3=new Hyperlink(i18n.text("audioSource"));mp3.setOnAction(e -> getHostServices().showDocument("https://www.mp3quran.net"));
        Label tafsirCredit=new Label(i18n.text("tafsirTitle")+"\n"+i18n.text("tafsirAttribution",TafsirText.VERSION));tafsirCredit.setWrapText(true);
        Hyperlink tafsirSource=new Hyperlink(i18n.text("tafsirTerms"));tafsirSource.setOnAction(e -> getHostServices().showDocument(TafsirText.TERMS));
        Button license=button("fontLicense",() -> {
            try {
                var utf8=java.nio.charset.StandardCharsets.UTF_8;
                var notices=new StringBuilder();
                for(String file:List.of("KFGQPC-Hafs.txt","Scheherazade-OFL.txt","Surah-Names.txt","Amiri-OFL.txt","ReemKufi-OFL.txt")) {
                    try(var in=Objects.requireNonNull(getClass().getResourceAsStream("/licenses/"+file))) {
                        notices.append(file).append("\n\n").append(new String(in.readAllBytes(),utf8)).append("\n\n");
                    }
                }
                var area=new TextArea(notices.toString());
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
        if(isMushaf()){
            var reading=new VBox(14,label("design"),designChoice(),wrapped("designHelp"),new Separator(),faceTitle,face,faceHelp,preview,label("fontSize"),font,next,
                    new Separator(),widgetSettings(),new Separator(),label("windows"),startupChoice,runningChoice,wrapped(startup.supported()?"windowsHelp":"windowsUnpackaged"),
                    new Separator(),label("shortcuts"),wrapped("shortcutsHelp"));
            var about=new VBox(14,updatesPane,new Separator(),label("storage"),storage,folder,wrapped("privacy"),new Separator(),suggestions,
                    new Separator(),label("credits"),credits,tanzil,mp3,license,tafsirCredit,tafsirSource);
            return new SettingsPage(i18n,reading,about);
        }
        VBox box=new VBox(14,label("design"),designChoice(),wrapped("designHelp"),new Separator(),updatesPane,new Separator(),label("quality"),qualityChoice(),wrapped("qualityNote"),new Separator(),faceTitle,face,faceHelp,preview,label("fontSize"),font,next,new Separator(),widgetSettings(),new Separator(),label("windows"),startupChoice,runningChoice,wrapped(startup.supported()?"windowsHelp":"windowsUnpackaged"),new Separator(),label("shortcuts"),wrapped("shortcutsHelp"),new Separator(),
                label("storage"),storage,folder,wrapped("privacy"),new Separator(),suggestions,new Separator(),label("credits"),credits,tanzil,mp3,license,tafsirCredit,tafsirSource);
        box.setPadding(new Insets(18));box.setMaxWidth(850);
        ScrollPane scroll=LayoutSupport.scrollForm(box);scroll.setId("settings-pane");return scroll;
    }

    private void chooseRecitation(Recitation recitation,boolean localOnly){chooseRecitation(recitation,localOnly,false);}
    private void chooseRecitation(Recitation recitation,boolean localOnly,boolean autoplay){
        savePosition();selectedRecitation=recitation;store.setPreference("recitation",recitation.code());
        int number=localOnly?LocalRecitations.startingSurah(recitation.code(),selectedSurah,downloads.values(),store.history()):selectedSurah;
        library.recitation(recitation);refreshReciters();surahs.refresh();
        selectSurah(number,autoplay);
        // The mushaf design shows the chosen recitation beside the list, so there it stays on that page.
        if(localOnly&&!isMushaf())page.set("read");
    }
    private void refreshReciters(){
        if(reciters==null)return;
        reciters.update(catalogue,downloads.values(),selectedRecitation);
        if(quickReciters!=null)quickReciters.update(catalogue,downloads.values(),selectedRecitation);
        if(widgetReciters!=null)widgetReciters.update(catalogue,downloads.values(),selectedRecitation);
        reciterChoice.setText((selectedRecitation==null?i18n.text("reciterOptions"):recitationName(selectedRecitation))+"  ▾");
    }
    private void connection(String key){connection=key;if(reciters!=null)reciters.status(i18n.text(key));if(quickReciters!=null)quickReciters.status(i18n.text(key));if(widgetReciters!=null)widgetReciters.status(i18n.text(key));}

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
            if(page.get().equals("library"))library.focusSearch();
            else {
                // The surah list is beside every page of the classic design except these two.
                if(isMushaf()||Set.of("settings","duas").contains(page.get()))page.set("read");
                surahSearch.requestFocus();surahSearch.selectAll();
            }
        }
        else if(e.getCode()==KeyCode.D&&page.get().equals("read"))reader.toggleBookmark();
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
        openWindow();page.set("duas");duasPane.open(duas.adhkar().nearest());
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
        var small=new CheckMenuItem(i18n.text("widget"));small.setSelected(widgetShown.get());small.setOnAction(e -> widgetShown.set(small.isSelected()));
        items.addAll(List.of(new SeparatorMenuItem(),small,start,keep,new SeparatorMenuItem(),menuItem("trayQuit",Platform::exit)));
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
        boolean available=selectedRecitation!=null&&selectedRecitation.surahs().contains(selectedSurah);
        var download=selectedRecitation==null?null:downloads.get(selectedRecitation.code()+":"+selectedSurah);
        reader.download(available,download);
        widget.update(quran.surah(selectedSurah),selectedRecitation==null?i18n.text("reciterOptions"):recitationName(selectedRecitation),available,download);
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
        if(saved!=null)saved.update(store.history(),store.readings(),store.bookmarks());
    }
    private boolean isDark(){return "dark".equals(store.getPreference("theme","light"));}
    private void applyTheme(){root.getStyleClass().remove("dark");if(isDark())root.getStyleClass().add("dark");widget.dark(isDark());}
    private Button button(String key,Runnable action){Button b=new Button(i18n.text(key));b.setOnAction(e -> action.run());return b;}
    private Label label(String key){Label l=new Label(i18n.text(key));l.getStyleClass().add("section-title");return l;}
    private Label wrapped(String key){Label l=new Label(i18n.text(key));l.setWrapText(true);l.getStyleClass().add("muted");return l;}
    private Tab tab(String key,Node content){var tab=new Tab(i18n.text(key),content);tab.setUserData(key);return tab;}
    private String recitationName(Recitation r){return r.name(i18n.arabic())+" · "+i18n.text(r.style());}
    private String date(long time){return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(i18n.locale()).format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()));}
    private void message(String key){
        if(notice!=null)notice.setText(i18n.text(key));
        // These two only describe a normal start, which needs no message over the page.
        else if(shell!=null&&!key.equals("welcome")&&!key.equals("checking"))shell.say(i18n.text(key));
    }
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
        if(widget!=null){saveWidget();widget.close();}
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
        try{if(adhkarWrites!=null)adhkarWrites.close();}catch(RuntimeException e){
            e.printStackTrace();
            var error=new Alert(Alert.AlertType.ERROR,i18n.text("duaSaveError"));error.showAndWait();
        }
        try{if(store!=null)store.close();}catch(Exception e){e.printStackTrace();}
        try{if(appLock!=null)appLock.release();if(lockChannel!=null)lockChannel.close();}catch(IOException e){e.printStackTrace();}
    }
}
