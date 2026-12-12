package controller;

import domain.Utilizator;
import javafx.beans.property.SimpleLongProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import repository.RepositoryException;
import service.RaportService;
import service.RaportService.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Controller managing the 4 reports window (R1-R4) using record DTOs and JavaFX charts.
 */
public class ReportsController {
    @FXML private Label headerLabel;

    @FXML private DatePicker fromDatePicker;
    @FXML private DatePicker toDatePicker;
    @FXML private TableView<ActivitateItem> istoricTable;
    @FXML private TableColumn<ActivitateItem, String> istTipCol;
    @FXML private TableColumn<ActivitateItem, String> istDetaliiCol;
    @FXML private TableColumn<ActivitateItem, LocalDateTime> istDataCol;

    @FXML private Spinner<Integer> topNSpinner;
    @FXML private TableView<UserStat> topNTable;
    @FXML private TableColumn<UserStat, Long> topIdCol;
    @FXML private TableColumn<UserStat, String> topNumeCol;
    @FXML private TableColumn<UserStat, Long> topPrieteniCol;

    @FXML private TableView<SugestiePrieten> sugestiiTable;
    @FXML private TableColumn<SugestiePrieten, Long> sugIdCol;
    @FXML private TableColumn<SugestiePrieten, String> sugNumeCol;
    @FXML private TableColumn<SugestiePrieten, Long> sugComuniCol;

    @FXML private PieChart statusPieChart;
    @FXML private BarChart<String, Number> prieteniiBarChart;

    private final ObservableList<ActivitateItem> istoricModel = FXCollections.observableArrayList();
    private final ObservableList<UserStat> topNModel = FXCollections.observableArrayList();
    private final ObservableList<SugestiePrieten> sugestiiModel = FXCollections.observableArrayList();

    private RaportService raportService;
    private Utilizator currentUser;

    @FXML
    public void initialize() {
        istTipCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().tip()));
        istDetaliiCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().detalii()));
        istDataCol.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().data()));
        istoricTable.setItems(istoricModel);

        topIdCol.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().user().getId()));
        topNumeCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().user().getFirstName() + " " + c.getValue().user().getLastName()));
        topPrieteniCol.setCellValueFactory(c -> new SimpleLongProperty(c.getValue().nrPrieteni()).asObject());
        topNTable.setItems(topNModel);

        sugIdCol.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().user().getId()));
        sugNumeCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().user().getFirstName() + " " + c.getValue().user().getLastName()));
        sugComuniCol.setCellValueFactory(c -> new SimpleLongProperty(c.getValue().prieteniComuni()).asObject());
        sugestiiTable.setItems(sugestiiModel);

        topNSpinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 100, 5));
        fromDatePicker.setValue(LocalDate.now().minusMonths(1));
        toDatePicker.setValue(LocalDate.now());
    }

    public void setService(RaportService raportService, Utilizator currentUser) {
        this.raportService = raportService;
        this.currentUser = currentUser;
        headerLabel.setText("Rapoarte pentru: " + currentUser.getFirstName() + " " + currentUser.getLastName()
                + " (ID: " + currentUser.getId() + ")");
        handleLoadTopN();
        handleLoadSugestii();
        handleLoadStatistici();
    }

    @FXML
    private void handleLoadIstoric() {
        try {
            List<ActivitateItem> items = raportService.getIstoricPerioada(
                    currentUser.getId(), fromDatePicker.getValue(), toDatePicker.getValue());
            istoricModel.setAll(items);
            if (items.isEmpty()) {
                MessageAlert.showInformationMessage("Raport gol", "Nu exista activitate in perioada selectata.");
            }
        } catch (IllegalArgumentException | RepositoryException e) {
            MessageAlert.showErrorMessage("Perioada invalida", e.getMessage());
        }
    }

    @FXML
    private void handleLoadTopN() {
        try {
            List<UserStat> stats = raportService.getTopNUtilizatori(topNSpinner.getValue());
            topNModel.setAll(stats);
            if (stats.isEmpty()) {
                MessageAlert.showInformationMessage("Raport gol", "Nu exista utilizatori in baza de date.");
            }
        } catch (IllegalArgumentException | RepositoryException e) {
            MessageAlert.showErrorMessage("Eroare Top N", e.getMessage());
        }
    }

    @FXML
    private void handleLoadSugestii() {
        try {
            List<SugestiePrieten> sugestii = raportService.getSugestiiPrietenie(currentUser.getId());
            sugestiiModel.setAll(sugestii);
            if (sugestii.isEmpty()) {
                MessageAlert.showInformationMessage("Raport gol", "Nu exista sugestii de prietenie pentru acest utilizator.");
            }
        } catch (IllegalArgumentException | RepositoryException e) {
            MessageAlert.showErrorMessage("Eroare sugestii", e.getMessage());
        }
    }

    @FXML
    private void handleLoadStatistici() {
        try {
            StatisticiRaport stat = raportService.getStatistici(currentUser.getId());

            ObservableList<PieChart.Data> pieData = FXCollections.observableArrayList();
            for (StatusStat s : stat.cereriPeStatus()) {
                pieData.add(new PieChart.Data(s.status().name() + " (" + s.count() + ")", s.count()));
            }
            statusPieChart.setData(pieData);

            prieteniiBarChart.getData().clear();
            XYChart.Series<String, Number> series = new XYChart.Series<>();
            series.setName("Prietenii noi");
            for (LunaPrieteniiStat l : stat.prieteniiPeLuni()) {
                series.getData().add(new XYChart.Data<>(l.luna().toString(), l.count()));
            }
            prieteniiBarChart.getData().add(series);
        } catch (IllegalArgumentException | RepositoryException e) {
            MessageAlert.showErrorMessage("Eroare statistici", e.getMessage());
        }
    }
}