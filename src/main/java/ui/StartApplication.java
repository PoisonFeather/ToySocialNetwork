package ui;

import controller.MainController;
import domain.validators.UtilizatorValidator;
import domain.validators.ValidationException;
import factory.RepositoryFactory;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;
import service.SocialNetworkService;

/**
 * Main JavaFX entry point for the Social Network application.
 */
public class StartApplication extends Application {

    @Override
    public void start(Stage primaryStage) throws Exception {
        RepositoryFactory factory = RepositoryFactory.getInstance();

        SocialNetworkService service = new SocialNetworkService(
                factory.createUtilizatorRepository(new UtilizatorValidator()),
                factory.createPrietenieRepository(p -> {
                    if (p.getIdUser1() == null || p.getIdUser2() == null || p.getIdUser1().equals(p.getIdUser2())) {
                        throw new ValidationException("Prietenie invalida!");
                    }
                }),
                factory.createCererePrietenieRepository(c -> {
                    if (c.getFrom() == null || c.getTo() == null || c.getFrom().equals(c.getTo())) {
                        throw new ValidationException("Cerere de prietenie invalida!");
                    }
                })
        );

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/main-view.fxml"));
        Scene scene = new Scene(loader.load());

        MainController controller = loader.getController();
        controller.setService(service, factory.getPageSize());

        primaryStage.setTitle("ToySocialNetwork - Lab 7");
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}