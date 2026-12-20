package com.ramreader;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.control.Label;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.transform.Scale;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class TreeCanvasPane extends Pane {
    private static final double NODE_WIDTH = 156;
    private static final double NODE_HEIGHT = 86;
    private static final double H_GAP = 104;
    private static final double V_GAP = 128;
    private static final double PADDING_X = 64;
    private static final double PADDING_Y = 48;

    private static final double MIN_SCALE = 0.05;
    private static final double MAX_SCALE = 2.2;
    private static final double FIT_MARGIN = 24;

    public enum NodeState {
        NORMAL,
        NEW,
        MUTATED
    }

    private record PositionedNode(TreeNode node, double x, double y, int depth, NodeState state) {
    }

    private final Pane treeLayer = new Pane();
    private final Group zoomGroup = new Group(treeLayer);
    private final Scale scaleTransform = new Scale(1.0, 1.0, 0, 0);

    private final Map<String, Long> prevSnapshot = new HashMap<>();
    private final Map<String, NodeState> currentStates = new HashMap<>();
    private final List<Line> edgeLines = new ArrayList<>();
    private final List<Label> sideTags = new ArrayList<>();

    private TreeNode currentRoot;
    private String selectedAddr;
    private Consumer<TreeNode> onNodeSelected = node -> {};
    private Consumer<Double> onZoomChanged = scale -> {};
    private Consumer<Boolean> onAutoFitChanged = enabled -> {};

    private double viewportWidth = 800;
    private double viewportHeight = 420;
    private double contentWidth = 0;
    private double contentHeight = 0;
    private boolean autoFit = true;
    private double currentScale = 1.0;
    private boolean updatingLayout = false;

    public TreeCanvasPane() {
        setStyle("-fx-background-color: #002b36;");
        setMinSize(0, 0);
        treeLayer.getTransforms().add(scaleTransform);
        treeLayer.setPickOnBounds(false);

        setOnMouseClicked(e -> {
            if (selectedAddr != null) {
                selectedAddr = null;
                onNodeSelected.accept(null);
                redraw();
            }
        });

        addEventFilter(ScrollEvent.SCROLL, e -> {
            if (e.isControlDown() && currentRoot != null) {
                double factor = e.getDeltaY() > 0 ? 1.15 : (1.0 / 1.15);
                zoomBy(factor);
                e.consume();
            }
        });
    }

    public void setOnNodeSelected(Consumer<TreeNode> listener) {
        this.onNodeSelected = listener != null ? listener : node -> {};
    }

    public void setOnZoomChanged(Consumer<Double> listener) {
        this.onZoomChanged = listener != null ? listener : scale -> {};
    }

    public void setOnAutoFitChanged(Consumer<Boolean> listener) {
        this.onAutoFitChanged = listener != null ? listener : enabled -> {};
    }

    public boolean isAutoFit() {
        return autoFit;
    }

    public double getCurrentScale() {
        return currentScale;
    }

    public void setAutoFit(boolean enabled) {
        if (this.autoFit != enabled) {
            this.autoFit = enabled;
            onAutoFitChanged.accept(this.autoFit);
        }
        applyZoomAndCenter();
    }

    public void resetAutoFit() {
        this.autoFit = true;
        onAutoFitChanged.accept(true);
        applyZoomAndCenter();
    }

    public void zoomBy(double factor) {
        if (currentRoot == null) {
            return;
        }
        if (this.autoFit) {
            this.autoFit = false;
            onAutoFitChanged.accept(false);
        }
        this.currentScale = clampScale(this.currentScale * factor);
        applyZoomAndCenter();
    }

    private double clampScale(double value) {
        return Math.max(MIN_SCALE, Math.min(MAX_SCALE, value));
    }

    public void setViewportSize(double width, double height) {
        if (updatingLayout || width <= 0 || height <= 0) {
            return;
        }
        double w = Math.floor(width);
        double h = Math.floor(height);
        if (Math.abs(this.viewportWidth - w) > 2.0 || Math.abs(this.viewportHeight - h) > 2.0) {
            this.viewportWidth = w;
            this.viewportHeight = h;
            if (currentRoot == null) {
                redraw();
            } else {
                applyZoomAndCenter();
            }
        }
    }

    public void selectByAddr(String addr) {
        if (addr == null) {
            selectedAddr = null;
            onNodeSelected.accept(null);
            redraw();
            return;
        }
        TreeNode found = findByAddr(currentRoot, addr);
        if (found != null) {
            selectedAddr = found.addr();
            onNodeSelected.accept(found);
            redraw();
        }
    }

    public String getSelectedAddr() {
        return selectedAddr;
    }

    public NodeState getNodeState(String addr) {
        return currentStates.getOrDefault(addr, NodeState.NORMAL);
    }

    public List<TreeNode> getPathToAddr(String addr) {
        if (currentRoot == null || addr == null) {
            return Collections.emptyList();
        }
        List<TreeNode> path = new ArrayList<>();
        if (findPath(currentRoot, addr, path)) {
            return path;
        }
        return Collections.emptyList();
    }

    private boolean findPath(TreeNode node, String addr, List<TreeNode> path) {
        if (node == null) {
            return false;
        }
        path.add(node);
        if (addr.equals(node.addr())) {
            return true;
        }
        if (findPath(node.left(), addr, path) || findPath(node.right(), addr, path)) {
            return true;
        }
        path.remove(path.size() - 1);
        return false;
    }

    public void updateTree(TreeNode newRoot) {
        Map<String, Long> nextSnapshot = new HashMap<>();
        currentStates.clear();
        computeDiff(newRoot, nextSnapshot);

        prevSnapshot.clear();
        prevSnapshot.putAll(nextSnapshot);
        currentRoot = newRoot;

        if (selectedAddr != null) {
            TreeNode updatedSelection = findByAddr(currentRoot, selectedAddr);
            if (updatedSelection != null) {
                onNodeSelected.accept(updatedSelection);
            } else {
                selectedAddr = null;
                onNodeSelected.accept(null);
            }
        }

        redraw();
    }

    private void computeDiff(TreeNode node, Map<String, Long> nextSnapshot) {
        if (node == null) {
            return;
        }
        String addr = node.addr();
        Long oldData = prevSnapshot.get(addr);
        if (oldData == null) {
            currentStates.put(addr, NodeState.NEW);
        } else if (!oldData.equals(node.data())) {
            currentStates.put(addr, NodeState.MUTATED);
        } else {
            currentStates.put(addr, NodeState.NORMAL);
        }
        nextSnapshot.put(addr, node.data());
        computeDiff(node.left(), nextSnapshot);
        computeDiff(node.right(), nextSnapshot);
    }

    private TreeNode findByAddr(TreeNode node, String addr) {
        if (node == null) {
            return null;
        }
        if (addr.equals(node.addr())) {
            return node;
        }
        TreeNode leftMatch = findByAddr(node.left(), addr);
        if (leftMatch != null) {
            return leftMatch;
        }
        return findByAddr(node.right(), addr);
    }

    private void redraw() {
        treeLayer.getChildren().clear();
        edgeLines.clear();
        sideTags.clear();

        if (currentRoot == null) {
            getChildren().clear();
            contentWidth = 0;
            contentHeight = 0;
            currentScale = 1.0;
            scaleTransform.setX(1.0);
            scaleTransform.setY(1.0);

            double safeW = Math.max(1, Math.floor(viewportWidth) - 2);
            double safeH = Math.max(1, Math.floor(viewportHeight) - 2);
            setPrefSize(safeW, safeH);

            VBox emptyBox = new VBox(6);
            emptyBox.setAlignment(Pos.CENTER);
            emptyBox.setMouseTransparent(true);

            Label title = new Label("root == NULL");
            title.setStyle(
                    "-fx-text-fill: #2aa198;" +
                    "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                    "-fx-font-size: 16px;" +
                    "-fx-font-weight: bold;"
            );

            Label hint = new Label("Üst çubuktan sayı ekleyip Enter, ADD veya +25 ile writer.exe belleğinde düğüm oluştur.");
            hint.setStyle("-fx-text-fill: #657b83; -fx-font-size: 12px;");

            emptyBox.getChildren().addAll(title, hint);
            emptyBox.setPrefSize(safeW, safeH);
            emptyBox.resizeRelocate(0, 0, safeW, safeH);
            getChildren().add(emptyBox);
            emptyBox.applyCss();
            emptyBox.layout();
            onZoomChanged.accept(1.0);
            return;
        }

        // In-Order X + Depth Y layout guarantees zero overlap even for skewed BST chains
        Map<String, PositionedNode> positioned = new LinkedHashMap<>();
        int[] colCounter = {0};
        int[] maxDepth = {0};
        assignLayout(currentRoot, 0, colCounter, maxDepth, positioned);

        int totalCols = colCounter[0];
        contentWidth = Math.max(
                NODE_WIDTH + PADDING_X * 2,
                PADDING_X * 2 + Math.max(0, totalCols - 1) * H_GAP + NODE_WIDTH
        );
        contentHeight = Math.max(
                NODE_HEIGHT + PADDING_Y * 2,
                PADDING_Y * 2 + maxDepth[0] * V_GAP + NODE_HEIGHT
        );

        treeLayer.setPrefSize(contentWidth, contentHeight);
        treeLayer.setMinSize(contentWidth, contentHeight);
        treeLayer.setMaxSize(contentWidth, contentHeight);

        // Pass 1: Draw crisp flat edges beneath node boxes
        for (PositionedNode parentPos : positioned.values()) {
            TreeNode parent = parentPos.node();
            if (parent.left() != null) {
                PositionedNode childPos = positioned.get(parent.left().addr());
                if (childPos != null) {
                    drawEdge(parentPos, childPos, true);
                }
            }
            if (parent.right() != null) {
                PositionedNode childPos = positioned.get(parent.right().addr());
                if (childPos != null) {
                    drawEdge(parentPos, childPos, false);
                }
            }
        }

        // Pass 2: Draw sharp VS Code Solarized Dark struct-box node cards
        for (PositionedNode pos : positioned.values()) {
            treeLayer.getChildren().add(buildStructNodeCard(pos));
        }

        if (getChildren().size() != 1 || getChildren().get(0) != zoomGroup) {
            getChildren().setAll(zoomGroup);
        }

        treeLayer.applyCss();
        treeLayer.layout();

        applyZoomAndCenter();
    }

    private void applyZoomAndCenter() {
        if (updatingLayout || currentRoot == null || contentWidth <= 0 || contentHeight <= 0) {
            return;
        }

        updatingLayout = true;
        try {
            double safeW = Math.max(1, Math.floor(viewportWidth) - 2);
            double safeH = Math.max(1, Math.floor(viewportHeight) - 2);

            if (autoFit) {
                double fitX = Math.max(MIN_SCALE, (safeW - FIT_MARGIN) / contentWidth);
                double fitY = Math.max(MIN_SCALE, (safeH - FIT_MARGIN) / contentHeight);
                currentScale = clampScale(Math.min(1.0, Math.min(fitX, fitY)));
            }

            scaleTransform.setX(currentScale);
            scaleTransform.setY(currentScale);

            // LOD compensation: keep edges visible when zoomed far out (e.g. 200 nodes)
            double strokeW = Math.min(6.0, 1.5 / Math.max(0.20, currentScale));
            for (Line line : edgeLines) {
                line.setStrokeWidth(strokeW);
            }
            boolean showTags = currentScale >= 0.42;
            for (Label tag : sideTags) {
                tag.setVisible(showTags);
                tag.setManaged(showTags);
            }

            double scaledW = Math.ceil(contentWidth * currentScale);
            double scaledH = Math.ceil(contentHeight * currentScale);

            double boxW;
            double boxH;
            if (autoFit) {
                // Keep strictly inside viewport so ScrollPane never toggles scrollbars
                boxW = safeW;
                boxH = safeH;
            } else {
                // Manual zoom: overflow depends only on scaled content size
                boxW = Math.max(safeW, scaledW);
                boxH = Math.max(safeH, scaledH);
            }

            setPrefSize(boxW, boxH);

            double offsetX = Math.max(0.0, (boxW - scaledW) / 2.0);
            double offsetY = boxH > scaledH
                    ? Math.min(36.0, (boxH - scaledH) / 4.0)
                    : 0.0;
            zoomGroup.relocate(offsetX, offsetY);

            onZoomChanged.accept(currentScale);
        } finally {
            updatingLayout = false;
        }
    }

    private void assignLayout(
            TreeNode node,
            int depth,
            int[] colCounter,
            int[] maxDepth,
            Map<String, PositionedNode> out
    ) {
        if (node == null) {
            return;
        }
        assignLayout(node.left(), depth + 1, colCounter, maxDepth, out);

        int col = colCounter[0]++;
        if (depth > maxDepth[0]) {
            maxDepth[0] = depth;
        }

        double x = PADDING_X + NODE_WIDTH / 2.0 + col * H_GAP;
        double y = PADDING_Y + NODE_HEIGHT / 2.0 + depth * V_GAP;
        NodeState state = currentStates.getOrDefault(node.addr(), NodeState.NORMAL);
        out.put(node.addr(), new PositionedNode(node, x, y, depth, state));

        assignLayout(node.right(), depth + 1, colCounter, maxDepth, out);
    }

    private void drawEdge(PositionedNode parent, PositionedNode child, boolean isLeft) {
        double startX = parent.x();
        double startY = parent.y() + NODE_HEIGHT / 2.0;
        double endX = child.x();
        double endY = child.y() - NODE_HEIGHT / 2.0;

        String colorHex = isLeft ? "#2aa198" : "#6c71c4";

        Line line = new Line(startX, startY, endX, endY);
        line.setStroke(Color.web(colorHex, 0.85));
        line.setStrokeWidth(1.5);
        line.setStrokeLineCap(StrokeLineCap.SQUARE);
        line.setMouseTransparent(true);
        edgeLines.add(line);
        treeLayer.getChildren().add(line);

        Label sideTag = new Label(isLeft ? "L" : "R");
        sideTag.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        sideTag.setStyle(
                "-fx-background-color: #002b36;" +
                "-fx-text-fill: " + colorHex + ";" +
                "-fx-border-color: " + colorHex + ";" +
                "-fx-border-width: 1;" +
                "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                "-fx-font-size: 9.5px;" +
                "-fx-font-weight: bold;" +
                "-fx-padding: 0 3 0 3;"
        );
        sideTag.setMouseTransparent(true);
        double midX = (startX + endX) / 2.0;
        double midY = (startY + endY) / 2.0;
        sideTag.relocate(midX - 8, midY - 8);
        sideTags.add(sideTag);
        treeLayer.getChildren().add(sideTag);
    }

    private VBox buildStructNodeCard(PositionedNode pos) {
        TreeNode node = pos.node();
        boolean isSelected = node.addr().equals(selectedAddr);

        String borderColor;
        String borderWidth;
        String headerBg;
        String tagText;
        String tagColor;

        switch (pos.state()) {
            case NEW -> {
                borderColor = "#859900";
                borderWidth = "1.5";
                headerBg = "#17311a";
                tagText = "NEW";
                tagColor = "#b7e46b";
            }
            case MUTATED -> {
                borderColor = "#b58900";
                borderWidth = "1.5";
                headerBg = "#332906";
                tagText = "MOD";
                tagColor = "#f5cf5b";
            }
            default -> {
                borderColor = "#0e4350";
                borderWidth = "1";
                headerBg = "#073642";
                tagText = pos.depth() == 0 ? "ROOT" : "D" + pos.depth();
                tagColor = pos.depth() == 0 ? "#268bd2" : "#657b83";
            }
        }

        if (isSelected) {
            borderColor = "#268bd2";
            borderWidth = "2";
        }

        VBox card = new VBox(0);
        card.setPrefSize(NODE_WIDTH, NODE_HEIGHT);
        card.setMinSize(NODE_WIDTH, NODE_HEIGHT);
        card.setMaxSize(NODE_WIDTH, NODE_HEIGHT);
        card.setCursor(Cursor.HAND);
        card.setStyle(
                "-fx-background-color: #00212b;" +
                "-fx-border-color: " + borderColor + ";" +
                "-fx-border-width: " + borderWidth + ";" +
                "-fx-background-radius: 2;" +
                "-fx-border-radius: 2;"
        );

        // Row 1: RAM Address header + state badge
        Label addrLabel = new Label(node.addr());
        addrLabel.setMinHeight(Region.USE_PREF_SIZE);
        addrLabel.setStyle(
                "-fx-text-fill: #2aa198;" +
                "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                "-fx-font-size: 9.5px;"
        );

        Label tagLabel = new Label(tagText);
        tagLabel.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        tagLabel.setStyle(
                "-fx-text-fill: " + tagColor + ";" +
                "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                "-fx-font-size: 9.5px;" +
                "-fx-font-weight: bold;"
        );

        Region headerSpacer = new Region();
        HBox.setHgrow(headerSpacer, Priority.ALWAYS);

        HBox header = new HBox(4, addrLabel, headerSpacer, tagLabel);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(3, 6, 3, 6));
        header.setMinHeight(20);
        header.setStyle(
                "-fx-background-color: " + headerBg + ";" +
                "-fx-border-color: #0e4350;" +
                "-fx-border-width: 0 0 1 0;"
        );

        // Row 2: Prominent unclipped node data value
        Label valueLabel = new Label(String.valueOf(node.data()));
        valueLabel.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        valueLabel.setStyle(
                "-fx-text-fill: #fdf6e3;" +
                "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                "-fx-font-size: 20px;" +
                "-fx-font-weight: bold;"
        );

        StackPane valueBox = new StackPane(valueLabel);
        valueBox.setAlignment(Pos.CENTER);
        valueBox.setMinHeight(38);
        VBox.setVgrow(valueBox, Priority.ALWAYS);

        // Row 3: Left / Right child pointer summary strip
        String leftText = node.left() != null ? "L:" + node.left().data() : "L:null";
        String rightText = node.right() != null ? "R:" + node.right().data() : "R:null";

        Label leftPtrLabel = new Label(leftText);
        leftPtrLabel.setMinHeight(Region.USE_PREF_SIZE);
        leftPtrLabel.setStyle(
                "-fx-text-fill: " + (node.left() != null ? "#2aa198" : "#586e75") + ";" +
                "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                "-fx-font-size: 10px;"
        );

        Label rightPtrLabel = new Label(rightText);
        rightPtrLabel.setMinHeight(Region.USE_PREF_SIZE);
        rightPtrLabel.setStyle(
                "-fx-text-fill: " + (node.right() != null ? "#6c71c4" : "#586e75") + ";" +
                "-fx-font-family: 'Consolas', 'Courier New', monospace;" +
                "-fx-font-size: 10px;"
        );

        Region footerSpacer = new Region();
        HBox.setHgrow(footerSpacer, Priority.ALWAYS);

        HBox footer = new HBox(4, leftPtrLabel, footerSpacer, rightPtrLabel);
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.setPadding(new Insets(2, 6, 2, 6));
        footer.setMinHeight(20);
        footer.setStyle(
                "-fx-background-color: #001d25;" +
                "-fx-border-color: #0e4350;" +
                "-fx-border-width: 1 0 0 0;"
        );

        card.getChildren().addAll(header, valueBox, footer);
        card.resizeRelocate(
                pos.x() - NODE_WIDTH / 2.0,
                pos.y() - NODE_HEIGHT / 2.0,
                NODE_WIDTH,
                NODE_HEIGHT
        );

        card.setOnMouseClicked(e -> {
            e.consume();
            selectedAddr = node.addr();
            onNodeSelected.accept(node);
            redraw();
        });

        return card;
    }
}
