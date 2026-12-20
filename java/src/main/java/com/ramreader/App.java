package com.ramreader;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class App extends Application {
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final int MAX_LOG_ENTRIES = 80;

    private record ExplorerItem(String branch, TreeNode node) {
        @Override
        public String toString() {
            if (node == null) {
                return "root == NULL";
            }
            return branch + "  " + node.data() + "   [" + node.addr() + "]";
        }
    }

    private record NodeRow(
            String data,
            String addr,
            String depth,
            String left,
            String right,
            String state
    ) {
    }

    private final TreeEngine engine = new TreeEngine();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bst-engine-worker");
        t.setDaemon(true);
        return t;
    });
    private final Random random = new Random();

    private final Map<String, TreeItem<ExplorerItem>> explorerIndex = new HashMap<>();
    private final Map<String, NodeRow> tableIndex = new HashMap<>();

    private TreeCanvasPane canvas;
    private ScrollPane canvasScroll;
    private TreeNode currentRoot;
    private TreeNode selectedNode;
    private int snapshotCount = 0;
    private boolean syncingSelection = false;

    private TextField valueField;
    private Button addButton;
    private Button deleteButton;
    private Button randomButton;
    private Button batchRandomButton;
    private Button readButton;
    private Button autoFitButton;

    private Label breadcrumbLabel;
    private Label zoomPercentLabel;
    private TreeView<ExplorerItem> explorerTree;
    private VBox outlineBody;
    private TableView<NodeRow> nodesTable;
    private ListView<String> logList;
    private TextArea inOrderArea;

    private Label statusLabel;
    private Label statusPidLabel;
    private Label statusRootLabel;
    private Label statusCountLabel;
    private Label statusHeightLabel;
    private Label statusSnapshotLabel;
    private Label statusZoomLabel;

    @Override
    public void start(Stage stage) {
        BorderPane root = new BorderPane();
        root.setStyle("-fx-background-color: #002b36;");

        root.setTop(buildTopCommandBar());
        root.setCenter(buildWorkbench());
        root.setBottom(buildStatusBar());

        Scene scene = new Scene(root, 1280, 780);
        loadThemeCss(scene);

        stage.setTitle("BSTree-RamReader — Solarized RAM Workbench");
        stage.setMinWidth(960);
        stage.setMinHeight(620);
        stage.setScene(scene);
        stage.show();

        startEngineAsync();
    }

    private void loadThemeCss(Scene scene) {
        URL cssUrl = getClass().getResource("/com/ramreader/theme.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
            return;
        }
        Path[] candidates = {
                Path.of("src", "main", "resources", "com", "ramreader", "theme.css"),
                Path.of("java", "src", "main", "resources", "com", "ramreader", "theme.css"),
                Path.of("D:\\BSTree-RamReader\\java\\src\\main\\resources\\com\\ramreader\\theme.css")
        };
        for (Path p : candidates) {
            if (Files.exists(p)) {
                scene.getStylesheets().add(p.toAbsolutePath().normalize().toUri().toString());
                return;
            }
        }
    }

    private HBox buildTopCommandBar() {
        Label tabBadge = new Label("BSTree-RamReader  •  C1/C2 RAM");
        tabBadge.setStyle(
                "-fx-background-color: #002b36;" +
                "-fx-text-fill: #fdf6e3;" +
                "-fx-border-color: #268bd2 #0e4350 transparent #0e4350;" +
                "-fx-border-width: 2 1 0 1;" +
                "-fx-padding: 6 12 6 12;" +
                "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                "-fx-font-size: 11.5px;" +
                "-fx-font-weight: bold;"
        );

        valueField = new TextField();
        valueField.setPromptText("değer (ör. 50)");
        valueField.setPrefWidth(130);
        valueField.setOnAction(e -> handleAdd());

        addButton = makeIdeButton("ADD", "ide-btn-add");
        addButton.setOnAction(e -> handleAdd());

        deleteButton = makeIdeButton("DEL", "ide-btn-del");
        deleteButton.setOnAction(e -> handleDelete());

        randomButton = makeIdeButton("+ Rastgele", null);
        randomButton.setOnAction(e -> handleRandomAdd());

        batchRandomButton = makeIdeButton("+25", null);
        batchRandomButton.setOnAction(e -> handleBatchRandomAdd(25));

        readButton = makeIdeButton("READ", "ide-btn-read");
        readButton.setOnAction(e -> handleRead());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox legend = new HBox(10,
                makeTagLegend("NEW", "#b7e46b", "#17311a", "#859900"),
                makeTagLegend("MOD", "#f5cf5b", "#332906", "#b58900"),
                makeTagLegend("SEL", "#7dc7f7", "#073642", "#268bd2")
        );
        legend.setAlignment(Pos.CENTER_RIGHT);

        HBox bar = new HBox(8, tabBadge, valueField, addButton, deleteButton, randomButton, batchRandomButton, readButton, spacer, legend);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(0, 12, 0, 0));
        bar.setStyle("-fx-background-color: #00212b; -fx-border-color: #0e4350; -fx-border-width: 0 0 1 0;");
        return bar;
    }

    private Label makeTagLegend(String text, String fg, String bg, String border) {
        Label tag = new Label(text);
        tag.setStyle(
                "-fx-background-color: " + bg + ";" +
                "-fx-text-fill: " + fg + ";" +
                "-fx-border-color: " + border + ";" +
                "-fx-border-width: 1;" +
                "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                "-fx-font-size: 9.5px;" +
                "-fx-font-weight: bold;" +
                "-fx-padding: 1 5 1 5;"
        );
        return tag;
    }

    private Button makeIdeButton(String text, String extraClass) {
        Button btn = new Button(text);
        btn.getStyleClass().add("ide-btn");
        if (extraClass != null) {
            btn.getStyleClass().add(extraClass);
        }
        return btn;
    }

    private SplitPane buildWorkbench() {
        SplitPane mainSplit = new SplitPane();
        mainSplit.setOrientation(Orientation.HORIZONTAL);
        mainSplit.getItems().addAll(buildLeftSidebar(), buildEditorAndBottomPanel());
        mainSplit.setDividerPositions(0.22);
        return mainSplit;
    }

    private SplitPane buildLeftSidebar() {
        // Top: Gezgin (Live BST TreeView)
        VBox explorerPane = new VBox(0);
        explorerPane.setStyle("-fx-background-color: #00212b;");
        explorerPane.getChildren().add(makeSidebarHeader("GEZGİN — AĞAÇ"));

        explorerTree = new TreeView<>();
        explorerTree.setShowRoot(true);
        VBox.setVgrow(explorerTree, Priority.ALWAYS);
        explorerTree.getSelectionModel().selectedItemProperty().addListener((obs, oldItem, newItem) -> {
            if (syncingSelection || newItem == null || newItem.getValue() == null || newItem.getValue().node() == null) {
                return;
            }
            syncSelectionFromExternal(newItem.getValue().node().addr());
        });
        explorerPane.getChildren().add(explorerTree);

        // Bottom: Anahat (Selected Node C-Struct Inspector)
        VBox outlinePane = new VBox(0);
        outlinePane.setStyle("-fx-background-color: #00212b;");
        outlinePane.getChildren().add(makeSidebarHeader("ANAHAT — STRUCT"));

        outlineBody = new VBox(6);
        outlineBody.setPadding(new Insets(10, 10, 10, 10));
        ScrollPane outlineScroll = new ScrollPane(outlineBody);
        outlineScroll.setFitToWidth(true);
        outlineScroll.setStyle("-fx-background: #00212b; -fx-background-color: #00212b;");
        VBox.setVgrow(outlineScroll, Priority.ALWAYS);
        outlinePane.getChildren().add(outlineScroll);

        refreshOutlinePanel();

        SplitPane sidebarSplit = new SplitPane();
        sidebarSplit.setOrientation(Orientation.VERTICAL);
        sidebarSplit.getItems().addAll(explorerPane, outlinePane);
        sidebarSplit.setDividerPositions(0.56);
        sidebarSplit.setMinWidth(230);
        return sidebarSplit;
    }

    private Label makeSidebarHeader(String text) {
        Label header = new Label(text);
        header.setMaxWidth(Double.MAX_VALUE);
        header.setPadding(new Insets(6, 10, 6, 10));
        header.setStyle(
                "-fx-background-color: #00212b;" +
                "-fx-text-fill: #93a1a1;" +
                "-fx-border-color: #0e4350;" +
                "-fx-border-width: 0 0 1 0;" +
                "-fx-font-size: 10.5px;" +
                "-fx-font-weight: bold;"
        );
        return header;
    }

    private SplitPane buildEditorAndBottomPanel() {
        // Top Editor: Breadcrumb + Dynamic Tree Canvas
        VBox editorBox = new VBox(0);
        editorBox.setStyle("-fx-background-color: #002b36;");

        breadcrumbLabel = new Label("writer.exe  ›  &root");
        breadcrumbLabel.setStyle(
                "-fx-text-fill: #657b83;" +
                "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                "-fx-font-size: 11px;"
        );
        HBox.setHgrow(breadcrumbLabel, Priority.ALWAYS);

        Button zoomOutBtn = makeCompactZoomButton("−");
        zoomOutBtn.setOnAction(e -> canvas.zoomBy(1.0 / 1.18));

        zoomPercentLabel = new Label("100%");
        zoomPercentLabel.setMinWidth(42);
        zoomPercentLabel.setAlignment(Pos.CENTER);
        zoomPercentLabel.setStyle(
                "-fx-text-fill: #93a1a1;" +
                "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                "-fx-font-size: 10.5px;"
        );

        Button zoomInBtn = makeCompactZoomButton("+");
        zoomInBtn.setOnAction(e -> canvas.zoomBy(1.18));

        autoFitButton = new Button("Auto-Fit");
        autoFitButton.setOnAction(e -> canvas.resetAutoFit());
        styleAutoFitButton(true);

        HBox zoomBar = new HBox(4, zoomOutBtn, zoomPercentLabel, zoomInBtn, autoFitButton);
        zoomBar.setAlignment(Pos.CENTER_RIGHT);

        HBox breadcrumbBar = new HBox(10, breadcrumbLabel, zoomBar);
        breadcrumbBar.setAlignment(Pos.CENTER_LEFT);
        breadcrumbBar.setPadding(new Insets(3, 10, 3, 12));
        breadcrumbBar.setStyle(
                "-fx-background-color: #002b36;" +
                "-fx-border-color: #0e4350;" +
                "-fx-border-width: 0 0 1 0;"
        );

        canvas = new TreeCanvasPane();
        canvas.setOnNodeSelected(node -> {
            this.selectedNode = node;
            refreshOutlinePanel();
            refreshBreadcrumb();
            syncSelectionToViews(node != null ? node.addr() : null);
        });
        canvas.setOnZoomChanged(scale -> {
            int pct = Math.max(1, (int) Math.round(scale * 100.0));
            zoomPercentLabel.setText(pct + "%");
            if (statusZoomLabel != null) {
                statusZoomLabel.setText("Zoom: " + pct + "%");
            }
        });
        canvas.setOnAutoFitChanged(enabled -> {
            styleAutoFitButton(enabled);
            updateScrollPolicies(enabled);
        });

        canvasScroll = new ScrollPane(canvas);
        canvasScroll.setPannable(true);
        canvasScroll.setFitToWidth(false);
        canvasScroll.setFitToHeight(false);
        updateScrollPolicies(true);
        canvasScroll.viewportBoundsProperty().addListener((obs, oldBounds, newBounds) ->
                canvas.setViewportSize(newBounds.getWidth(), newBounds.getHeight())
        );
        VBox.setVgrow(canvasScroll, Priority.ALWAYS);

        editorBox.getChildren().addAll(breadcrumbBar, canvasScroll);

        // Bottom VS Code Panel: TableView + Terminal Log + In-Order output
        TabPane bottomTabs = buildBottomPanelTabs();

        SplitPane rightSplit = new SplitPane();
        rightSplit.setOrientation(Orientation.VERTICAL);
        rightSplit.getItems().addAll(editorBox, bottomTabs);
        rightSplit.setDividerPositions(0.68);
        return rightSplit;
    }

    private TabPane buildBottomPanelTabs() {
        TabPane tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        // Tab 1: Live table of all nodes & their data
        nodesTable = buildNodesTable();
        Tab nodesTab = new Tab("DÜĞÜMLER VE VERİLER", nodesTable);

        // Tab 2: Terminal / C1 <-> C2 protocol stream
        logList = new ListView<>();
        logList.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("-fx-background-color: transparent;");
                } else {
                    setText(item);
                    String color = item.contains("ERR ") ? "#dc322f"
                            : item.contains("ADD ") ? "#859900"
                            : item.contains("DEL ") ? "#cb4b16"
                            : "#93a1a1";
                    setStyle("-fx-background-color: transparent; -fx-text-fill: " + color + ";");
                }
            }
        });
        Tab terminalTab = new Tab("TERMİNAL / AKIŞ", logList);

        // Tab 3: In-Order traversal output
        inOrderArea = new TextArea();
        inOrderArea.setEditable(false);
        inOrderArea.setWrapText(true);
        Tab inOrderTab = new Tab("IN-ORDER ÇIKTI", inOrderArea);

        tabPane.getTabs().addAll(nodesTab, terminalTab, inOrderTab);
        return tabPane;
    }

    private TableView<NodeRow> buildNodesTable() {
        TableView<NodeRow> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPlaceholder(new Label("Ağaç boş — düğüm eklendiğinde tüm RAM verileri burada listelenir."));

        TableColumn<NodeRow, String> dataCol = new TableColumn<>("Değer (data)");
        dataCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().data()));

        TableColumn<NodeRow, String> addrCol = new TableColumn<>("RAM Adresi");
        addrCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().addr()));
        addrCol.setCellFactory(col -> coloredMonoCell("#2aa198"));

        TableColumn<NodeRow, String> depthCol = new TableColumn<>("Derinlik");
        depthCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().depth()));

        TableColumn<NodeRow, String> leftCol = new TableColumn<>("Sol (left)");
        leftCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().left()));

        TableColumn<NodeRow, String> rightCol = new TableColumn<>("Sağ (right)");
        rightCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().right()));

        TableColumn<NodeRow, String> stateCol = new TableColumn<>("Durum");
        stateCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().state()));
        stateCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    String color = switch (item) {
                        case "NEW" -> "#859900";
                        case "MOD" -> "#b58900";
                        default -> "#657b83";
                    };
                    setStyle("-fx-text-fill: " + color + "; -fx-font-weight: bold;");
                }
            }
        });

        table.getColumns().addAll(dataCol, addrCol, depthCol, leftCol, rightCol, stateCol);

        table.getSelectionModel().selectedItemProperty().addListener((obs, oldRow, newRow) -> {
            if (syncingSelection || newRow == null) {
                return;
            }
            syncSelectionFromExternal(newRow.addr());
        });

        return table;
    }

    private TableCell<NodeRow, String> coloredMonoCell(String colorHex) {
        return new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    setStyle("-fx-text-fill: " + colorHex + ";");
                }
            }
        };
    }

    private HBox buildStatusBar() {
        statusLabel = new Label("Başlatılıyor...");
        statusLabel.setStyle("-fx-text-fill: #eee8d5; -fx-font-size: 11px;");

        statusPidLabel = makeStatusMetric("PID: —");
        statusRootLabel = makeStatusMetric("&root: —");
        statusCountLabel = makeStatusMetric("Düğüm: 0");
        statusHeightLabel = makeStatusMetric("Yükseklik: 0");
        statusSnapshotLabel = makeStatusMetric("Snapshot: #0");
        statusZoomLabel = makeStatusMetric("Zoom: 100%");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox bar = new HBox(14,
                statusLabel,
                spacer,
                statusPidLabel,
                statusRootLabel,
                statusCountLabel,
                statusHeightLabel,
                statusSnapshotLabel,
                statusZoomLabel
        );
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(3, 12, 3, 12));
        bar.setStyle("-fx-background-color: #00212b; -fx-border-color: #0e4350; -fx-border-width: 1 0 0 0;");
        return bar;
    }

    private Button makeCompactZoomButton(String text) {
        Button btn = new Button(text);
        btn.setStyle(
                "-fx-background-color: #073642;" +
                "-fx-text-fill: #eee8d5;" +
                "-fx-border-color: #0e4350;" +
                "-fx-border-width: 1;" +
                "-fx-border-radius: 2;" +
                "-fx-background-radius: 2;" +
                "-fx-padding: 1 7 1 7;" +
                "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                "-fx-font-size: 11px;" +
                "-fx-font-weight: bold;" +
                "-fx-cursor: hand;"
        );
        return btn;
    }

    private void updateScrollPolicies(boolean autoFitEnabled) {
        if (canvasScroll == null) {
            return;
        }
        ScrollPane.ScrollBarPolicy policy = autoFitEnabled
                ? ScrollPane.ScrollBarPolicy.NEVER
                : ScrollPane.ScrollBarPolicy.AS_NEEDED;
        canvasScroll.setHbarPolicy(policy);
        canvasScroll.setVbarPolicy(policy);
        if (autoFitEnabled) {
            canvasScroll.setHvalue(0);
            canvasScroll.setVvalue(0);
        }
    }

    private void styleAutoFitButton(boolean enabled) {
        if (autoFitButton == null) {
            return;
        }
        String bg = enabled ? "#0b4661" : "#073642";
        String fg = enabled ? "#7dc7f7" : "#657b83";
        String border = enabled ? "#268bd2" : "#0e4350";
        autoFitButton.setStyle(
                "-fx-background-color: " + bg + ";" +
                "-fx-text-fill: " + fg + ";" +
                "-fx-border-color: " + border + ";" +
                "-fx-border-width: 1;" +
                "-fx-border-radius: 2;" +
                "-fx-background-radius: 2;" +
                "-fx-padding: 1 7 1 7;" +
                "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                "-fx-font-size: 10.5px;" +
                "-fx-font-weight: bold;" +
                "-fx-cursor: hand;"
        );
    }

    private Label makeStatusMetric(String text) {
        Label label = new Label(text);
        label.setStyle(
                "-fx-text-fill: #93a1a1;" +
                "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                "-fx-font-size: 11px;"
        );
        return label;
    }

    private void syncSelectionFromExternal(String addr) {
        syncingSelection = true;
        try {
            canvas.selectByAddr(addr);
        } finally {
            syncingSelection = false;
        }
    }

    private void syncSelectionToViews(String addr) {
        if (syncingSelection) {
            return;
        }
        syncingSelection = true;
        try {
            if (addr == null) {
                explorerTree.getSelectionModel().clearSelection();
                nodesTable.getSelectionModel().clearSelection();
            } else {
                TreeItem<ExplorerItem> treeItem = explorerIndex.get(addr);
                if (treeItem != null) {
                    explorerTree.getSelectionModel().select(treeItem);
                }
                NodeRow row = tableIndex.get(addr);
                if (row != null) {
                    nodesTable.getSelectionModel().select(row);
                    nodesTable.scrollTo(row);
                }
            }
        } finally {
            syncingSelection = false;
        }
    }

    private void refreshBreadcrumb() {
        String base = "writer.exe (PID " + (engine.getWriterPid() > 0 ? engine.getWriterPid() : "—") + ")"
                + "  ›  &root (" + (engine.getRootPtrHex() != null ? engine.getRootPtrHex() : "—") + ")";

        if (selectedNode == null) {
            breadcrumbLabel.setText(base);
            return;
        }

        List<TreeNode> path = canvas.getPathToAddr(selectedNode.addr());
        if (path.isEmpty()) {
            breadcrumbLabel.setText(base);
            return;
        }

        StringBuilder sb = new StringBuilder(base);
        for (TreeNode n : path) {
            sb.append("  ›  ").append(n.data());
        }
        sb.append("  [").append(selectedNode.addr()).append("]");
        breadcrumbLabel.setText(sb.toString());
    }

    private void refreshOutlinePanel() {
        outlineBody.getChildren().clear();

        if (selectedNode == null) {
            outlineBody.getChildren().addAll(
                    makeStructRow("struct", "TreeNode (24 B)", "#268bd2"),
                    makeStructRow("PID", engine.getWriterPid() > 0 ? String.valueOf(engine.getWriterPid()) : "—", "#2aa198"),
                    makeStructRow("&root", engine.getRootPtrHex() != null ? engine.getRootPtrHex() : "—", "#2aa198"),
                    makeStructRow("düğüm", String.valueOf(countNodes(currentRoot)), "#eee8d5"),
                    makeStructRow("yükseklik", String.valueOf(height(currentRoot)), "#eee8d5"),
                    new Separator(),
                    makeHintText("Bir düğüme tıkla: RAM adresi, çocuk pointer'ları ve tek tıkla silme burada açılır.")
            );
            return;
        }

        TreeNode node = selectedNode;
        TreeCanvasPane.NodeState state = canvas.getNodeState(node.addr());
        String stateColor = switch (state) {
            case NEW -> "#859900";
            case MUTATED -> "#b58900";
            case NORMAL -> "#93a1a1";
        };
        String stateText = switch (state) {
            case NEW -> "NEW (malloc)";
            case MUTATED -> "MOD (aynı adres)";
            case NORMAL -> "OK (sabit)";
        };

        Label titleData = new Label("data = " + node.data());
        titleData.setStyle(
                "-fx-text-fill: #fdf6e3;" +
                "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                "-fx-font-size: 15px;" +
                "-fx-font-weight: bold;"
        );

        outlineBody.getChildren().addAll(
                titleData,
                makeStructRow("durum", stateText, stateColor),
                makeStructRow("addr", node.addr(), "#2aa198"),
                makeChildPointerRow("left", node.left()),
                makeChildPointerRow("right", node.right()),
                new Separator(),
                makeStructRow("alt boyut", String.valueOf(countNodes(node)), "#eee8d5"),
                makeStructRow("alt yükseklik", String.valueOf(height(node)), "#eee8d5")
        );

        Button delBtn = makeIdeButton("DEL " + node.data() + " (bu düğümü sil)", "ide-btn-del");
        delBtn.setMaxWidth(Double.MAX_VALUE);
        delBtn.setOnAction(e -> runDelete(node.data()));
        VBox.setMargin(delBtn, new Insets(6, 0, 0, 0));
        outlineBody.getChildren().add(delBtn);
    }

    private HBox makeStructRow(String key, String val, String valColor) {
        Label k = new Label(key);
        k.setStyle(
                "-fx-text-fill: #657b83;" +
                "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                "-fx-font-size: 11px;"
        );
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label v = new Label(val);
        v.setStyle(
                "-fx-text-fill: " + valColor + ";" +
                "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                "-fx-font-size: 11px;" +
                "-fx-font-weight: bold;"
        );
        HBox row = new HBox(6, k, spacer, v);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private HBox makeChildPointerRow(String key, TreeNode child) {
        Label k = new Label(key);
        k.setStyle(
                "-fx-text-fill: #657b83;" +
                "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                "-fx-font-size: 11px;"
        );
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        if (child == null) {
            Label nullLabel = new Label("NULL");
            nullLabel.setStyle(
                    "-fx-text-fill: #586e75;" +
                    "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                    "-fx-font-size: 11px;"
            );
            HBox row = new HBox(6, k, spacer, nullLabel);
            row.setAlignment(Pos.CENTER_LEFT);
            return row;
        }

        Hyperlink link = new Hyperlink(child.data() + " @ " + child.addr());
        link.setOnAction(e -> canvas.selectByAddr(child.addr()));
        HBox row = new HBox(6, k, spacer, link);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private Label makeHintText(String text) {
        Label hint = new Label(text);
        hint.setWrapText(true);
        hint.setStyle("-fx-text-fill: #586e75; -fx-font-size: 11px;");
        return hint;
    }

    private void rebuildExplorerAndTable(TreeNode root) {
        explorerIndex.clear();
        tableIndex.clear();

        syncingSelection = true;
        try {
            if (root == null) {
                explorerTree.setRoot(new TreeItem<>(new ExplorerItem("ROOT", null)));
                nodesTable.getItems().clear();
                inOrderArea.setText("(ağaç boş — root == NULL)");
                return;
            }

            TreeItem<ExplorerItem> treeRoot = buildExplorerItem(root, "ROOT");
            explorerTree.setRoot(treeRoot);

            List<NodeRow> rows = new ArrayList<>();
            List<String> inOrderLines = new ArrayList<>();
            collectTableAndInOrder(root, 0, rows, inOrderLines);

            nodesTable.getItems().setAll(rows);
            inOrderArea.setText(String.join("\n", inOrderLines));

            String selAddr = canvas.getSelectedAddr();
            if (selAddr != null) {
                TreeItem<ExplorerItem> item = explorerIndex.get(selAddr);
                if (item != null) {
                    explorerTree.getSelectionModel().select(item);
                }
                NodeRow row = tableIndex.get(selAddr);
                if (row != null) {
                    nodesTable.getSelectionModel().select(row);
                }
            }
        } finally {
            syncingSelection = false;
        }
    }

    private TreeItem<ExplorerItem> buildExplorerItem(TreeNode node, String branch) {
        TreeItem<ExplorerItem> item = new TreeItem<>(new ExplorerItem(branch, node));
        item.setExpanded(true);
        explorerIndex.put(node.addr(), item);
        if (node.left() != null) {
            item.getChildren().add(buildExplorerItem(node.left(), "L"));
        }
        if (node.right() != null) {
            item.getChildren().add(buildExplorerItem(node.right(), "R"));
        }
        return item;
    }

    private void collectTableAndInOrder(
            TreeNode node,
            int depth,
            List<NodeRow> rows,
            List<String> inOrderLines
    ) {
        if (node == null) {
            return;
        }
        collectTableAndInOrder(node.left(), depth + 1, rows, inOrderLines);

        TreeCanvasPane.NodeState st = canvas.getNodeState(node.addr());
        String stateText = switch (st) {
            case NEW -> "NEW";
            case MUTATED -> "MOD";
            case NORMAL -> "OK";
        };
        String leftStr = node.left() != null ? node.left().data() + " (" + node.left().addr() + ")" : "NULL";
        String rightStr = node.right() != null ? node.right().data() + " (" + node.right().addr() + ")" : "NULL";

        NodeRow row = new NodeRow(
                String.valueOf(node.data()),
                node.addr(),
                String.valueOf(depth),
                leftStr,
                rightStr,
                stateText
        );
        rows.add(row);
        tableIndex.put(node.addr(), row);
        inOrderLines.add(String.format("data=%-8d  addr=%-16s  depth=%d  [%s]", node.data(), node.addr(), depth, stateText));

        collectTableAndInOrder(node.right(), depth + 1, rows, inOrderLines);
    }

    private void startEngineAsync() {
        setControlsDisabled(true);
        setStatus("writer.exe ve reader.exe başlatılıyor...", false);

        String writerPath = resolveExePath("writer.exe");
        String readerPath = resolveExePath("reader.exe");

        worker.submit(() -> {
            try {
                engine.start(writerPath, readerPath);
                TreeNode initial = engine.readTree();
                Platform.runLater(() -> {
                    statusPidLabel.setText("PID: " + engine.getWriterPid());
                    statusRootLabel.setText("&root: " + engine.getRootPtrHex());
                    applyTreeSnapshot(initial, "START " + writerPath);
                    setControlsDisabled(false);
                    setStatus("Hazır — C1 (writer.exe) ve C2 (reader.exe) bağlı.", false);
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    setStatus("Başlatma hatası: " + e.getMessage(), true);
                    appendLog("ERR  START -> " + e.getMessage());
                });
            }
        });
    }

    private String resolveExePath(String exeName) {
        try {
            Path codeLocation = Path.of(App.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            Path baseDir = Files.isDirectory(codeLocation) ? codeLocation : codeLocation.getParent();
            if (baseDir != null) {
                Path besideJar = baseDir.resolve(exeName).normalize();
                if (Files.exists(besideJar)) {
                    return besideJar.toString();
                }
            }
        } catch (Exception ignored) {
        }

        Path inAppDir = Path.of("app", exeName).toAbsolutePath().normalize();
        if (Files.exists(inAppDir)) {
            return inAppDir.toString();
        }
        Path inCwd = Path.of(exeName).toAbsolutePath().normalize();
        if (Files.exists(inCwd)) {
            return inCwd.toString();
        }
        Path inParent = Path.of("..", exeName).toAbsolutePath().normalize();
        if (Files.exists(inParent)) {
            return inParent.toString();
        }
        return Path.of("D:\\BSTree-RamReader", exeName).toString();
    }

    private void handleAdd() {
        Long value = parseInputValue();
        if (value == null) {
            return;
        }
        valueField.clear();
        runAdd(value);
    }

    private void handleDelete() {
        Long value = parseInputValue();
        if (value == null) {
            return;
        }
        valueField.clear();
        runDelete(value);
    }

    private void handleRandomAdd() {
        Set<Long> existing = new HashSet<>();
        collectValues(currentRoot, existing);

        long candidate;
        int attempts = 0;
        do {
            candidate = 1 + random.nextInt(9999);
            attempts++;
        } while (existing.contains(candidate) && attempts < 20000);

        runAdd(candidate);
    }

    private void handleBatchRandomAdd(int count) {
        Set<Long> existing = new HashSet<>();
        collectValues(currentRoot, existing);

        List<Long> values = new ArrayList<>(count);
        int attempts = 0;
        while (values.size() < count && attempts < 50000) {
            long candidate = 1 + random.nextInt(9999);
            attempts++;
            if (existing.add(candidate)) {
                values.add(candidate);
            }
        }
        if (values.isEmpty()) {
            setStatus("Yeni benzersiz rastgele sayı üretilemedi.", true);
            return;
        }

        setControlsDisabled(true);
        setStatus(values.size() + " düğüm ekleniyor...", false);
        worker.submit(() -> {
            try {
                TreeNode snapshot = null;
                for (long v : values) {
                    snapshot = engine.add(v);
                }
                final TreeNode finalSnapshot = snapshot;
                Platform.runLater(() -> {
                    applyTreeSnapshot(finalSnapshot, "ADD +" + values.size() + " (toplu)");
                    setControlsDisabled(false);
                    setStatus(values.size() + " düğüm eklendi → otomatik ölçek güncellendi.", false);
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    setControlsDisabled(false);
                    setStatus("Toplu ADD hatası: " + e.getMessage(), true);
                    appendLog("ERR  BATCH ADD -> " + e.getMessage());
                });
            }
        });
    }

    private void handleRead() {
        setControlsDisabled(true);
        worker.submit(() -> {
            try {
                TreeNode snapshot = engine.readTree();
                Platform.runLater(() -> {
                    applyTreeSnapshot(snapshot, "READ");
                    setControlsDisabled(false);
                    setStatus("RAM yeniden okundu (ReadProcessMemory).", false);
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    setControlsDisabled(false);
                    setStatus("READ hatası: " + e.getMessage(), true);
                    appendLog("ERR  READ -> " + e.getMessage());
                });
            }
        });
    }

    private void runAdd(long val) {
        setControlsDisabled(true);
        worker.submit(() -> {
            try {
                TreeNode snapshot = engine.add(val);
                Platform.runLater(() -> {
                    applyTreeSnapshot(snapshot, "ADD " + val);
                    setControlsDisabled(false);
                    setStatus("ADD " + val + " -> OK -> C2 READ tamamlandı.", false);
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    setControlsDisabled(false);
                    setStatus("ADD hatası: " + e.getMessage(), true);
                    appendLog("ERR  ADD " + val + " -> " + e.getMessage());
                });
            }
        });
    }

    private void runDelete(long val) {
        setControlsDisabled(true);
        worker.submit(() -> {
            try {
                TreeNode snapshot = engine.delete(val);
                Platform.runLater(() -> {
                    applyTreeSnapshot(snapshot, "DEL " + val);
                    setControlsDisabled(false);
                    setStatus("DEL " + val + " -> OK -> C2 READ tamamlandı.", false);
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    setControlsDisabled(false);
                    setStatus("DEL hatası: " + e.getMessage(), true);
                    appendLog("ERR  DEL " + val + " -> " + e.getMessage());
                });
            }
        });
    }

    private void applyTreeSnapshot(TreeNode root, String actionText) {
        currentRoot = root;
        snapshotCount++;

        canvas.updateTree(root);
        rebuildExplorerAndTable(root);

        int count = countNodes(root);
        int h = height(root);
        statusCountLabel.setText("Düğüm: " + count);
        statusHeightLabel.setText("Yükseklik: " + h);
        statusSnapshotLabel.setText("Snapshot: #" + snapshotCount);

        refreshBreadcrumb();
        refreshOutlinePanel();
        appendLog(actionText + "  (düğüm=" + count + ", yükseklik=" + h + ")");
    }

    private Long parseInputValue() {
        String raw = valueField.getText().trim();
        if (raw.isEmpty()) {
            setStatus("Lütfen bir tamsayı gir.", true);
            return null;
        }
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException e) {
            setStatus("Geçersiz sayı: " + raw, true);
            return null;
        }
    }

    private void setControlsDisabled(boolean disabled) {
        valueField.setDisable(disabled);
        addButton.setDisable(disabled);
        deleteButton.setDisable(disabled);
        randomButton.setDisable(disabled);
        batchRandomButton.setDisable(disabled);
        readButton.setDisable(disabled);
        outlineBody.setDisable(disabled);
    }

    private void setStatus(String message, boolean isError) {
        statusLabel.setText(message);
        statusLabel.setStyle(
                "-fx-text-fill: " + (isError ? "#dc322f" : "#eee8d5") + "; -fx-font-size: 11px;"
        );
    }

    private void appendLog(String entry) {
        String line = "[" + LocalTime.now().format(TIME_FMT) + "] " + entry;
        logList.getItems().add(0, line);
        if (logList.getItems().size() > MAX_LOG_ENTRIES) {
            logList.getItems().remove(MAX_LOG_ENTRIES, logList.getItems().size());
        }
    }

    private int countNodes(TreeNode node) {
        if (node == null) {
            return 0;
        }
        return 1 + countNodes(node.left()) + countNodes(node.right());
    }

    private int height(TreeNode node) {
        if (node == null) {
            return 0;
        }
        return 1 + Math.max(height(node.left()), height(node.right()));
    }

    private void collectValues(TreeNode node, Set<Long> out) {
        if (node == null) {
            return;
        }
        out.add(node.data());
        collectValues(node.left(), out);
        collectValues(node.right(), out);
    }

    @Override
    public void stop() {
        worker.shutdownNow();
        engine.close();
    }
}
