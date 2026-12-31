package com.tebm.v3.scene;

import java.util.stream.Stream;
import java.util.List;
import jakarta.persistence.Converter;
import com.tebm.v3.common.JsonColumn;
import com.tebm.v3.puzzle.Puzzle;
import com.fasterxml.jackson.core.type.TypeReference;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "scenes")
public class Scene {

    /** Piso desenhado pelo frontend quando a cena não tem imagem de mapa. */
    public enum Terrain { STONE, FOREST, PARCHMENT }

    @Id
    private UUID id;

    @Column(name = "campaign_id", nullable = false)
    private UUID campaignId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "map_asset_id")
    private UUID mapAssetId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Terrain terrain;

    @Column(name = "width_m", nullable = false)
    private double widthM;

    @Column(name = "height_m", nullable = false)
    private double heightM;

    @Column(name = "grid_enabled", nullable = false)
    private boolean gridEnabled;

    @Column(name = "round_number", nullable = false)
    private int round;

    @Column(name = "active_token_id")
    private UUID activeTokenId;

    @Column(name = "fog_enabled", nullable = false)
    private boolean fogEnabled;

    /** Quadrados de 1,5 m já revelados aos jogadores. */
    @Convert(converter = CellSet.Column.class)
    @Column(name = "revealed_cells", nullable = false, columnDefinition = "text")
    private CellSet revealed = CellSet.EMPTY;

    @Convert(converter = CellSet.Column.class)
    @Column(name = "difficult_cells", nullable = false, columnDefinition = "text")
    private CellSet difficult = CellSet.EMPTY;

    @Convert(converter = CellSet.Column.class)
    @Column(name = "wall_cells", nullable = false, columnDefinition = "text")
    private CellSet walls = CellSet.EMPTY;

    @Convert(converter = Props.class)
    @Column(nullable = false, columnDefinition = "text")
    private List<Prop> props = List.of();

    @Convert(converter = Puzzles.class)
    @Column(nullable = false, columnDefinition = "text")
    private List<Puzzle> puzzles = List.of();

    @Convert(converter = View.class)
    @Column(name = "player_view", columnDefinition = "text")
    private PlayerView playerView;

    /** null quando não há nada à mostra. */
    @Convert(converter = Card.class)
    @Column(columnDefinition = "text")
    private Handout handout;

    /** Última entrega de XP, para poder ser desfeita; null quando não há. */
    @Column(name = "last_award", columnDefinition = "text")
    private String lastAward;

    @Column(name = "presented_at")
    private Instant presentedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Duas gravações simultâneas: a segunda é recusada em vez de apagar a primeira. */
    @Version
    private Long version;

    protected Scene() {
    }

    static Scene create(UUID campaignId) {
        Scene scene = new Scene();
        scene.id = UUID.randomUUID();
        scene.campaignId = campaignId;
        scene.createdAt = Instant.now();
        return scene;
    }

    void configure(String name, UUID mapAssetId, Terrain terrain, double widthM, double heightM, boolean gridEnabled) {
        if (this.name != null) {
            int before = columns();
            int after = CellSet.count(widthM);
            revealed = revealed.resized(before, after, CellSet.count(heightM));
            difficult = difficult.resized(before, after, CellSet.count(heightM));
            walls = walls.resized(before, after, CellSet.count(heightM));
            props = props.stream().filter(p -> p.x() < widthM && p.y() < heightM).toList();
        }
        this.name = name.trim();
        this.mapAssetId = mapAssetId;
        this.terrain = terrain;
        this.widthM = widthM;
        this.heightM = heightM;
        this.gridEnabled = gridEnabled;
        this.updatedAt = Instant.now();
    }

    /** round 0 e token nulo = fora de combate. */
    public void setTurn(int round, UUID activeTokenId) {
        this.round = round;
        this.activeTokenId = activeTokenId;
    }

    public int columns() {
        return CellSet.count(widthM);
    }

    public int rows() {
        return CellSet.count(heightM);
    }

    public boolean isDifficult(int column, int row) {
        return difficult.contains(row * columns() + column);
    }

    public boolean isRevealed(int column, int row) {
        return !fogEnabled || revealed.contains(row * columns() + column);
    }

    /** Parede, porta fechada ou objeto sólido no quadrado. Uma porta aberta abre passagem até em uma parede. */
    public boolean isBlocked(int column, int row) {
        return isWall(column, row) || propsAt(column, row).anyMatch(Prop::blocks);
    }

    /** O que tapa a visão: parede ou porta fechada. */
    public boolean isWall(int column, int row) {
        Boolean door = propsAt(column, row).filter(p -> p.type() == Prop.Type.PORTA).map(p -> !p.open()).findFirst().orElse(null);
        return door != null ? door : walls.contains(row * columns() + column);
    }

    private Stream<Prop> propsAt(int column, int row) {
        return props.stream().filter(p -> (int) (p.x() / CellSet.SQUARE_M) == column && (int) (p.y() / CellSet.SQUARE_M) == row);
    }

    /** Paredes e objetos que os jogadores já viram. */
    public CellSet visibleWalls() {
        return fogEnabled ? walls.and(revealed) : walls;
    }

    public List<Prop> visibleProps() {
        return props.stream().filter(p -> isRevealed((int) (p.x() / CellSet.SQUARE_M), (int) (p.y() / CellSet.SQUARE_M))).toList();
    }

    public void setScenery(CellSet walls, List<Prop> props) {
        this.walls = walls;
        this.props = List.copyOf(props);
    }

    public CellSet getWalls() {
        return walls;
    }

    public List<Prop> getProps() {
        return props;
    }

    public List<Puzzle> getPuzzles() {
        return puzzles;
    }

    public void setPuzzles(List<Puzzle> puzzles) {
        this.puzzles = List.copyOf(puzzles);
    }

    public PlayerView getPlayerView() {
        return playerView == null ? PlayerView.DEFAULT : playerView;
    }

    void setPlayerView(PlayerView playerView) {
        this.playerView = playerView;
    }

    public Handout getHandout() {
        return handout;
    }

    void setHandout(Handout handout) {
        this.handout = handout;
    }

    public String getLastAward() {
        return lastAward;
    }

    public void setLastAward(String lastAward) {
        this.lastAward = lastAward;
    }

    @Converter
    static class Props extends JsonColumn<List<Prop>> {
        Props() {
            super(new TypeReference<>() { });
        }
    }

    @Converter
    static class Puzzles extends JsonColumn<List<Puzzle>> {
        Puzzles() {
            super(new TypeReference<>() { });
        }
    }

    @Converter
    static class View extends Optional<PlayerView> {
        View() {
            super(new TypeReference<>() { });
        }
    }

    @Converter
    static class Card extends Optional<Handout> {
        Card() {
            super(new TypeReference<>() { });
        }
    }

    /** Coluna que pode ser nula. */
    private abstract static class Optional<T> extends JsonColumn<T> {
        Optional(TypeReference<T> type) {
            super(type);
        }

        @Override
        public String convertToDatabaseColumn(T value) {
            return value == null ? null : super.convertToDatabaseColumn(value);
        }

        @Override
        public T convertToEntityAttribute(String value) {
            return value == null ? null : super.convertToEntityAttribute(value);
        }
    }

    public void setCells(boolean fogEnabled, CellSet revealed, CellSet difficult) {
        this.fogEnabled = fogEnabled;
        this.revealed = revealed;
        this.difficult = difficult;
    }

    public void present() {
        presentedAt = Instant.now();
    }

    public boolean isFogEnabled() {
        return fogEnabled;
    }

    public CellSet getRevealed() {
        return revealed;
    }

    public CellSet getDifficult() {
        return difficult;
    }

    public boolean inCombat() {
        return round > 0;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCampaignId() {
        return campaignId;
    }

    public String getName() {
        return name;
    }

    public UUID getMapAssetId() {
        return mapAssetId;
    }

    public Terrain getTerrain() {
        return terrain;
    }

    public double getWidthM() {
        return widthM;
    }

    public double getHeightM() {
        return heightM;
    }

    public boolean isGridEnabled() {
        return gridEnabled;
    }

    public int getRound() {
        return round;
    }

    public UUID getActiveTokenId() {
        return activeTokenId;
    }
}
