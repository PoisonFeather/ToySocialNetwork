module ToySocialNetwork {
    requires javafx.controls;
    requires javafx.fxml;
    requires java.sql;

    opens ui to javafx.graphics;
    opens controller to javafx.fxml;
    opens domain to javafx.base;

    exports ui;
    exports controller;
    exports domain;
    exports service;
    exports repository;
    exports repository.db;
    exports repository.file;
    exports factory;
    exports util.paging;
    exports util.observer;
}