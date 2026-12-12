package controller;

import domain.CererePrietenie;
import domain.FriendRequestStatus;
import domain.Utilizator;
import domain.validators.ValidationException;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.Modality;
import javafx.stage.Stage;
import repository.RepositoryException;
import service.CererePrietenieService;
import service.RaportService;
import service.SocialNetworkService;
import util.observer.Observer;
import util.paging.Page;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.stream.StreamSupport;

import service.RaportService;
/**
 * Main JavaFX controller managing paginated users, paginated friends, and friend requests.
 */
public class MainController implements Observer<String> {
    @FXML private TableView<Utilizator> usersTable;
    @FXML private TableColumn<Utilizator, Long> userIdCol;
    @FXML private TableColumn<Utilizator, String> userFirstNameCol;
    @FXML private TableColumn<Utilizator, String> userLastNameCol;
    @FXML private Label usersPageLabel;
    @FXML private Button prevUsersBtn;
    @FXML private Button nextUsersBtn;

    @FXML private Label selectedUserLabel;
    @FXML private TableView<Utilizator> friendsTable;
    @FXML private TableColumn<Utilizator, Long> friendIdCol;
    @FXML private TableColumn<Utilizator, String> friendFirstNameCol;
    @FXML private TableColumn<Utilizator, String> friendLastNameCol;
    @FXML private Label friendsPageLabel;
    @FXML private Button prevFriendsBtn;
    @FXML private Button nextFriendsBtn;

    @FXML private TextField targetUserIdField;
    @FXML private TableView<CererePrietenie> requestsTable;
    @FXML private TableColumn<CererePrietenie, Long> reqIdCol;
    @FXML private TableColumn<CererePrietenie, Long> reqFromCol;
    @FXML private TableColumn<CererePrietenie, FriendRequestStatus> reqStatusCol;
    @FXML private TableColumn<CererePrietenie, LocalDateTime> reqDateCol;

    private final ObservableList<Utilizator> usersModel = FXCollections.observableArrayList();
    private final ObservableList<Utilizator> friendsModel = FXCollections.observableArrayList();
    private final ObservableList<CererePrietenie> requestsModel = FXCollections.observableArrayList();
    private RaportService raportService;

    private SocialNetworkService service;
    private CererePrietenieService cerereService;
    private int pageSize = 3;
    private int currentUsersPage = 0;
    private int totalUsersPages = 1;
    private int currentFriendsPage = 0;
    private int totalFriendsPages = 1;
    private Long selectedUserId = null;

    @FXML
    public void initialize() {
        userIdCol.setCellValueFactory(new PropertyValueFactory<>("id"));
        userFirstNameCol.setCellValueFactory(new PropertyValueFactory<>("firstName"));
        userLastNameCol.setCellValueFactory(new PropertyValueFactory<>("lastName"));
        usersTable.setItems(usersModel);

        friendIdCol.setCellValueFactory(new PropertyValueFactory<>("id"));
        friendFirstNameCol.setCellValueFactory(new PropertyValueFactory<>("firstName"));
        friendLastNameCol.setCellValueFactory(new PropertyValueFactory<>("lastName"));
        friendsTable.setItems(friendsModel);

        reqIdCol.setCellValueFactory(new PropertyValueFactory<>("id"));
        reqFromCol.setCellValueFactory(new PropertyValueFactory<>("from"));
        reqStatusCol.setCellValueFactory(new PropertyValueFactory<>("status"));
        reqDateCol.setCellValueFactory(new PropertyValueFactory<>("date"));
        requestsTable.setItems(requestsModel);

        usersTable.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                selectedUserId = newVal.getId();
                currentFriendsPage = 0;
                selectedUserLabel.setText("Utilizator selectat: " + newVal.getFirstName() + " " + newVal.getLastName() + " (ID: " + selectedUserId + ")");
                loadFriendsAndRequests();
            }
        });
    }

    public void setService(SocialNetworkService service, CererePrietenieService cerereService, RaportService raportService, int pageSize) {
        this.service = service;
        this.cerereService = cerereService;
        this.pageSize = pageSize;
        this.service.addObserver(this);
        this.cerereService.addObserver(this);
        this.raportService = raportService;
        loadUsersPage();
    }

    @Override
    public void update(String event) {
        loadUsersPage();
        loadFriendsAndRequests();
    }

    private void loadUsersPage() {
        try {
            Page<Utilizator> page = service.getUtilizatoriOnPage(currentUsersPage, pageSize);
            int total = page.getTotalNumberOfElements();
            totalUsersPages = Math.max(1, (int) Math.ceil((double) total / pageSize));

            if (currentUsersPage >= totalUsersPages) {
                currentUsersPage = totalUsersPages - 1;
                page = service.getUtilizatoriOnPage(currentUsersPage, pageSize);
            }

            usersModel.setAll(StreamSupport.stream(page.getElementsOnPage().spliterator(), false).toList());
            usersPageLabel.setText("Pagina " + (currentUsersPage + 1) + " din " + totalUsersPages);
            prevUsersBtn.setDisable(currentUsersPage == 0);
            nextUsersBtn.setDisable(currentUsersPage + 1 >= totalUsersPages);
        } catch (RepositoryException | IllegalArgumentException | UnsupportedOperationException e) {
            MessageAlert.showErrorMessage("Eroare incarcare utilizatori", e.getMessage());
        }
    }

    private void loadFriendsAndRequests() {
        if (selectedUserId == null) {
            friendsModel.clear();
            requestsModel.clear();
            return;
        }
        try {
            Page<Utilizator> friendsPage = service.getPrieteniOnPage(selectedUserId, currentFriendsPage, pageSize);
            int total = friendsPage.getTotalNumberOfElements();
            totalFriendsPages = Math.max(1, (int) Math.ceil((double) total / pageSize));

            if (currentFriendsPage >= totalFriendsPages) {
                currentFriendsPage = totalFriendsPages - 1;
                friendsPage = service.getPrieteniOnPage(selectedUserId, currentFriendsPage, pageSize);
            }

            friendsModel.setAll(StreamSupport.stream(friendsPage.getElementsOnPage().spliterator(), false).toList());
            friendsPageLabel.setText("Pagina " + (currentFriendsPage + 1) + " din " + totalFriendsPages);
            prevFriendsBtn.setDisable(currentFriendsPage == 0);
            nextFriendsBtn.setDisable(currentFriendsPage + 1 >= totalFriendsPages);

            requestsModel.setAll(cerereService.getCereriPrimite(selectedUserId));
        } catch (RepositoryException | IllegalArgumentException | UnsupportedOperationException e) {
            selectedUserId = null;
            selectedUserLabel.setText("Utilizator selectat: niciunul");
            friendsModel.clear();
            requestsModel.clear();
        }
    }

    @FXML private void handlePrevUsers() {
        if (currentUsersPage > 0) {
            currentUsersPage--;
            loadUsersPage();
        }
    }

    @FXML private void handleNextUsers() {
        if (currentUsersPage + 1 < totalUsersPages) {
            currentUsersPage++;
            loadUsersPage();
        }
    }

    @FXML private void handlePrevFriends() {
        if (currentFriendsPage > 0) {
            currentFriendsPage--;
            loadFriendsAndRequests();
        }
    }

    @FXML private void handleNextFriends() {
        if (currentFriendsPage + 1 < totalFriendsPages) {
            currentFriendsPage++;
            loadFriendsAndRequests();
        }
    }

    @FXML private void handleAddUser() {
        openUserForm(null);
    }

    @FXML private void handleEditUser() {
        Utilizator selected = usersTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            MessageAlert.showErrorMessage("Selectie lipsa", "Selecteaza un utilizator din tabel pentru modificare!");
            return;
        }
        openUserForm(selected);
    }

    private void openUserForm(Utilizator user) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/edit-user-view.fxml"));
            Stage dialogStage = new Stage();
            dialogStage.setTitle(user == null ? "Adauga utilizator" : "Modifica utilizator");
            dialogStage.initModality(Modality.WINDOW_MODAL);
            dialogStage.initOwner(usersTable.getScene().getWindow());
            dialogStage.setScene(new Scene(loader.load()));

            EditUserController controller = loader.getController();
            controller.setService(service, dialogStage, user);
            dialogStage.showAndWait();
        } catch (IOException e) {
            MessageAlert.showErrorMessage("Eroare fereastra", "Nu s-a putut deschide formularul: " + e.getMessage());
        }
    }

    @FXML private void handleDeleteUser() {
        Utilizator selected = usersTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            MessageAlert.showErrorMessage("Selectie lipsa", "Selecteaza un utilizator pentru stergere!");
            return;
        }
        boolean confirmed = MessageAlert.showConfirmationMessage(
                "Confirmare stergere",
                "Sigur vrei sa stergi utilizatorul " + selected.getFirstName() + " " + selected.getLastName() + "?"
        );
        if (!confirmed) return;

        try {
            service.stergeUtilizator(selected.getId());
        } catch (ValidationException | RepositoryException | IllegalArgumentException e) {
            MessageAlert.showErrorMessage("Eroare stergere", e.getMessage());
        }
    }

    @FXML private void handleDeleteFriend() {
        if (selectedUserId == null) {
            MessageAlert.showErrorMessage("Selectie lipsa", "Selecteaza mai intai utilizatorul curent!");
            return;
        }
        Utilizator friend = friendsTable.getSelectionModel().getSelectedItem();
        if (friend == null) {
            MessageAlert.showErrorMessage("Selectie lipsa", "Selecteaza un prieten din lista!");
            return;
        }
        try {
            service.stergePrietenie(selectedUserId, friend.getId());
        } catch (ValidationException | RepositoryException | IllegalArgumentException e) {
            MessageAlert.showErrorMessage("Eroare stergere prietenie", e.getMessage());
        }
    }

    @FXML private void handleSendRequest() {
        if (selectedUserId == null) {
            MessageAlert.showErrorMessage("Selectie lipsa", "Selecteaza utilizatorul curent din tabelul din stanga!");
            return;
        }
        try {
            Long toId = Long.parseLong(targetUserIdField.getText().trim());
            cerereService.trimiteCererePrietenie(selectedUserId, toId);
            targetUserIdField.clear();
            MessageAlert.showInformationMessage("Succes", "Cererea de prietenie a fost trimisa!");
        } catch (NumberFormatException e) {
            MessageAlert.showErrorMessage("Input invalid", "Introdu un ID numeric valid!");
        } catch (ValidationException | RepositoryException | IllegalArgumentException e) {
            MessageAlert.showErrorMessage("Eroare trimitere cerere", e.getMessage());
        }
    }

    @FXML private void handleAcceptRequest() {
        respondToSelectedRequest(true);
    }

    @FXML private void handleRejectRequest() {
        respondToSelectedRequest(false);
    }

    @FXML
    private void handleOpenReports() {
        Utilizator selected = usersTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            MessageAlert.showErrorMessage("Selectie lipsa", "Selecteaza un utilizator pentru a genera rapoartele!");
            return;
        }
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/reports-view.fxml"));
            Stage stage = new Stage();
            stage.setTitle("Rapoarte - " + selected.getFirstName() + " " + selected.getLastName());
            stage.initModality(Modality.WINDOW_MODAL);
            stage.initOwner(usersTable.getScene().getWindow());
            stage.setScene(new Scene(loader.load()));

            ReportsController controller = loader.getController();
            controller.setService(raportService, selected);
            stage.show();
        } catch (IOException e) {
            MessageAlert.showErrorMessage("Eroare fereastra", "Nu s-au putut deschide rapoartele: " + e.getMessage());
        }
    }

    private void respondToSelectedRequest(boolean accept) {
        if (selectedUserId == null) {
            MessageAlert.showErrorMessage("Selectie lipsa", "Selecteaza utilizatorul curent!");
            return;
        }
        CererePrietenie selectedReq = requestsTable.getSelectionModel().getSelectedItem();
        if (selectedReq == null) {
            MessageAlert.showErrorMessage("Selectie lipsa", "Selecteaza o cerere din tabel!");
            return;
        }
        try {
            cerereService.raspundeCererePrietenie(selectedReq.getId(), selectedUserId, accept);
        } catch (ValidationException | RepositoryException | IllegalArgumentException e) {
            MessageAlert.showErrorMessage("Eroare raspuns cerere", e.getMessage());
        }
    }
}