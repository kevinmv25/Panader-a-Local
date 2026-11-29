
package com.mycompany.panaderia.local.Controllers.AdminController;

import com.panaderialocal.conexion.DAO.ProduccionDAO;
import com.panaderialocal.conexion.modelos.Produccion;

import java.io.IOException;
import java.net.URL;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DateCell;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

public class AgregarProduccionController {

    @FXML
    private ComboBox<String> cmbTipoPan;

    @FXML
    private TextField txtCantidad;

    @FXML
    private DatePicker dpFecha;

    @FXML private TableView<LineaProduccion> tablaProduccion;
    @FXML private TableColumn<LineaProduccion, String> colPanLista;
    @FXML private TableColumn<LineaProduccion, String> colCantidadLista;

    private final ObservableList<LineaProduccion> panesProduccion =
            FXCollections.observableArrayList();

    private final ProduccionDAO produccionDAO = new ProduccionDAO();

    @FXML
    public void initialize() {

        colPanLista.setCellValueFactory(fila ->
                new ReadOnlyStringWrapper(fila.getValue().getNombre()));
        colCantidadLista.setCellValueFactory(fila ->
                new ReadOnlyStringWrapper(
                        String.valueOf(fila.getValue().getCantidad())));
        tablaProduccion.setItems(panesProduccion);

        // Establecer la fecha actual.
        dpFecha.setValue(LocalDate.now());

        // Bloquear los días anteriores a la fecha actual.
        dpFecha.setDayCellFactory(param -> new DateCell() {

            @Override
            public void updateItem(LocalDate fecha, boolean empty) {
                super.updateItem(fecha, empty);

                if (empty || fecha.isBefore(LocalDate.now())) {
                    setDisable(true);
                }
            }
        });

        // Cargar los tipos de pan.
        try {
            List<String[]> panes = produccionDAO.obtenerPanes();

            for (String[] pan : panes) {
                cmbTipoPan.getItems().add(
                    pan[0] + " - " + pan[1]
                );
            }

        } catch (SQLException e) {
            mostrarAlerta(
                "Error",
                "No se pudieron cargar los tipos de pan."
            );
            e.printStackTrace();
        }
    }

    @FXML
    private void agregarPan() {
        if (cmbTipoPan.getValue() == null) {
            mostrarAlerta("Pan requerido", "Selecciona el pan que deseas agregar.");
            return;
        }

        final int cantidad;
        try {
            cantidad = Integer.parseInt(txtCantidad.getText().trim());
            if (cantidad <= 0) {
                mostrarAlerta("Cantidad inválida", "La cantidad debe ser mayor que cero.");
                return;
            }
        } catch (NumberFormatException ex) {
            mostrarAlerta("Cantidad inválida", "Escribe una cantidad entera válida.");
            return;
        }

        String[] datosPan = cmbTipoPan.getValue().split(" - ", 2);
        try {
            int idPan = Integer.parseInt(datosPan[0]);
            String nombrePan = datosPan.length > 1 ? datosPan[1] : cmbTipoPan.getValue();

            LineaProduccion existente = panesProduccion.stream()
                    .filter(linea -> linea.getIdPan() == idPan)
                    .findFirst()
                    .orElse(null);

            if (existente == null) {
                existente = new LineaProduccion(idPan, nombrePan, cantidad);
                panesProduccion.add(existente);
            } else {
                existente.setCantidad(Math.addExact(existente.getCantidad(), cantidad));
                tablaProduccion.refresh();
            }

            tablaProduccion.getSelectionModel().select(existente);
            cmbTipoPan.getSelectionModel().clearSelection();
            txtCantidad.clear();
        } catch (NumberFormatException ex) {
            mostrarAlerta("Pan inválido", "Vuelve a seleccionar el pan del catálogo.");
        } catch (ArithmeticException ex) {
            mostrarAlerta("Cantidad inválida", "La cantidad total de ese pan es demasiado grande.");
        }
    }

    @FXML
    private void quitarPan() {
        LineaProduccion seleccion = tablaProduccion.getSelectionModel().getSelectedItem();
        if (seleccion != null) {
            panesProduccion.remove(seleccion);
        }
    }

    @FXML
    private void guardarProduccion(ActionEvent event) {

        if (panesProduccion.isEmpty() || dpFecha.getValue() == null) {

            mostrarAlerta(
                "Datos incompletos",
                "Agrega al menos un pan a la lista y selecciona la fecha de producción."
            );
            return;
        }

        // Validar que la fecha no sea anterior a hoy.
        if (dpFecha.getValue().isBefore(LocalDate.now())) {

            mostrarAlerta(
                "Fecha inválida",
                "No puedes registrar una producción con una fecha anterior a hoy."
            );
            return;
        }

        try {
            List<Produccion> registros = new ArrayList<>();
            for (LineaProduccion linea : panesProduccion) {
                Produccion produccion = new Produccion();
                produccion.setFecha(dpFecha.getValue());
                produccion.setIdPan(linea.getIdPan());
                produccion.setCantidadProducida(linea.getCantidad());
                registros.add(produccion);
            }

            if (produccionDAO.registrarProducciones(registros)) {

                mostrarAlerta(
                    "Éxito",
                    "Se registraron " + registros.size()
                        + (registros.size() == 1 ? " tipo de pan." : " tipos de pan.")
                );

                cerrarVentana(event);

            } else {

                mostrarAlerta(
                    "Error",
                    "No se pudo registrar la producción."
                );
            }

        } catch (SQLException e) {

            mostrarAlerta(
                "Error",
                "No se pudo guardar la producción: "
                    + e.getMessage()
            );
            e.printStackTrace();
        }
    }

    private static final class LineaProduccion {
        private final int idPan;
        private final String nombre;
        private int cantidad;

        private LineaProduccion(int idPan, String nombre, int cantidad) {
            this.idPan = idPan;
            this.nombre = nombre;
            this.cantidad = cantidad;
        }

        private int getIdPan() { return idPan; }
        private String getNombre() { return nombre; }
        private int getCantidad() { return cantidad; }
        private void setCantidad(int cantidad) { this.cantidad = cantidad; }
    }

    /**
     * Regresa a la pantalla principal de producción.
     */
    @FXML
    private void volverProduccion(ActionEvent event) {
        abrirPantalla(
            event,
            "/com/mycompany/panaderia/local/Administrador/ProduccionDiaria.fxml"
        );
    }

    @FXML
    private void abrirMenuMateriales(ActionEvent event) {
        abrirPantalla(
            event,
            "/com/mycompany/panaderia/local/Administrador/menuMateriales.fxml"
        );
    }
    
    @FXML
    private void cerrarSesion(ActionEvent event) {
        abrirPantalla(
            event,
            "/com/mycompany/panaderia/local/Login.fxml"
        );
    }

    /**
     * Abre el catálogo de panes.
     */
    @FXML
    private void abrirCatalogo(ActionEvent event) {
        abrirPantalla(
            event,
            "/com/mycompany/panaderia/local/Administrador/loginAdministrador.fxml"
        );
    }

    @FXML
    private void abrirInicio(ActionEvent event) {
        abrirPantalla(
            event,
            "/com/mycompany/panaderia/local/Administrador/inicioAdmin.fxml"
        );
    }

    /**
     * Acción para abrir ventas.
     */
    @FXML
    private void abrirVentas(ActionEvent event) throws IOException {
        abrirPantalla(
            event,
            "/com/mycompany/panaderia/local/resumenVentas.fxml"
        );
    }

    @FXML
    private void abrirPedidos(ActionEvent event) throws IOException {

        abrirPantalla(
                event,
                "/com/mycompany/panaderia/local/Administrador/historialPedidos.fxml"
        );
    }
    
    /**
     * Conserva la función del botón Cancelar.
     */
    @FXML
    private void cancelar(ActionEvent event) {
        cerrarVentana(event);
    }

    /**
     * Cambia de pantalla en la misma ventana.
     */
    private void abrirPantalla(ActionEvent event, String ruta) {

        try {
            URL recurso = getClass().getResource(ruta);

            if (recurso == null) {
                mostrarAlerta(
                    "Pantalla no encontrada",
                    "No se encontró el archivo: " + ruta
                );
                return;
            }

            Parent root = FXMLLoader.load(recurso);

            Stage stage = (Stage) ((Node) event.getSource())
                .getScene()
                .getWindow();

            stage.setScene(new Scene(root));
            stage.show();

        } catch (IOException e) {
            mostrarAlerta(
                "Error de navegación",
                "No se pudo abrir la pantalla: "
                    + e.getMessage()
            );

            e.printStackTrace();
        }
    }

    /**
     * Cierra la ventana actual.
     */
    private void cerrarVentana(ActionEvent event) {
        Stage stage = (Stage) ((Node) event.getSource())
            .getScene()
            .getWindow();

        stage.close();
    }

    /**
     * Muestra mensajes al usuario.
     */
    private void mostrarAlerta(String titulo, String mensaje) {
        Alert alerta = new Alert(Alert.AlertType.INFORMATION);
        alerta.setTitle(titulo);
        alerta.setHeaderText(null);
        alerta.setContentText(mensaje);
        alerta.showAndWait();
    }
}
