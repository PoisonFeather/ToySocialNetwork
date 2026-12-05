package controller;

import domain.Utilizator;
import domain.validators.ValidationException;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import repository.RepositoryException;
import service.SocialNetworkService;

/**
 * Controller for the modal dialog used to add ({@code user == null}) or edit a {@link Utilizator}.
 */
public class EditUserController {
    @FXML
    private Label titleLabel;
    @FXML
    private TextField firstNameField;
    @FXML
    private TextField lastNameField;

    private SocialNetworkService service;
    private Stage dialogStage;
    private Utilizator currentUser;

    public void setService(SocialNetworkService service, Stage stage, Utilizator user) {
        this.service = service;
        this.dialogStage = stage;
        this.currentUser = user;

        if (user == null) {
            titleLabel.setText("Adauga utilizator nou");
        } else {
            titleLabel.setText("Modifica utilizator (ID: " + user.getId() + ")");
            firstNameField.setText(user.getFirstName());
            lastNameField.setText(user.getLastName());
        }
    }

    @FXML
    private void handleSave() {
        String firstName = firstNameField.getText().trim();
        String lastName = lastNameField.getText().trim();
        try {
            if (currentUser == null) {
                service.adaugaUtilizator(firstName, lastName);
            } else {
                service.modificaUtilizator(currentUser.getId(), firstName, lastName);
            }
            dialogStage.close();
        } catch (ValidationException | RepositoryException | IllegalArgumentException e) {
            MessageAlert.showErrorMessage("Eroare salvare utilizator", e.getMessage());
        }
    }

    @FXML
    private void handleCancel() {
        dialogStage.close();
    }
}