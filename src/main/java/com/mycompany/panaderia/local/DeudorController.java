package com.mycompany.panaderia.local;

import com.panaderialocal.conexion.DeudorDAO;
import com.panaderialocal.conexion.DeudorDAO.Deudor;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.stage.Stage;

public class DeudorController {

    @FXML private TextField txtNombre;
    @FXML private TextField txtTelefono;
    @FXML private TextField txtMonto;
    @FXML private TextField txtDescripcion;
    @FXML private Label lblMensaje;

    @FXML private TableView<Deudor> tablaDeudores;
    @FXML private TableColumn<Deudor, String> colNombre;
    @FXML private TableColumn<Deudor, String> colTelefono;
    @FXML private TableColumn<Deudor, String> colMonto;
    @FXML private TableColumn<Deudor, String> colFecha;
    @FXML private TableColumn<Deudor, String> colDescripcion;
    @FXML private TableColumn<Deudor, String> colEstado;
    @FXML private TableColumn<Deudor, Void> colAccion;

    @FXML private CheckBox chkVerPagadas;
    @FXML private Label lblTotalAdeudado;
    @FXML private Button btnGuardar;
    @FXML private Button btnCerrar;

    private static final String ESTILO_CAMPO_ERROR =
            "-fx-border-color: #B71C1C; -fx-border-width: 1.5; -fx-border-radius: 4;";

    private static final String ESTILO_ETIQUETA =
            "-fx-font-size: 11px; -fx-font-weight: bold; "
            + "-fx-background-radius: 10; -fx-padding: 3 12 3 12;";

    private static final String ESTILO_PENDIENTE = ESTILO_ETIQUETA
            + "-fx-background-color: #FFF3E0; -fx-text-fill: #B96A00;";

    private static final String ESTILO_PAGADA = ESTILO_ETIQUETA
            + "-fx-background-color: #E8F5E9; -fx-text-fill: #2E7D32;";

    private static final String ESTILO_BOTON_PAGO =
            "-fx-background-color: #2E7D32; -fx-text-fill: white; "
            + "-fx-font-weight: bold; -fx-font-size: 11px; "
            + "-fx-background-radius: 8; -fx-cursor: hand;";

    private final DeudorDAO dao = new DeudorDAO();

    private final ObservableList<Deudor> deudores =
            FXCollections.observableArrayList();

    @FXML
    public void initialize() {

        colNombre.setCellValueFactory(d ->
                new SimpleStringProperty(d.getValue().getNombre()));
        colTelefono.setCellValueFactory(d ->
                new SimpleStringProperty(texto(d.getValue().getTelefono())));
        colMonto.setCellValueFactory(d ->
                new SimpleStringProperty(moneda(d.getValue().getMonto())));
        colFecha.setCellValueFactory(d ->
                new SimpleStringProperty(texto(d.getValue().getFecha())));
        colDescripcion.setCellValueFactory(d ->
                new SimpleStringProperty(texto(d.getValue().getDescripcion())));
        colEstado.setCellValueFactory(d ->
                new SimpleStringProperty(d.getValue().getEstado()));

        configurarColumnaEstado();
        configurarColumnaAccion();

        tablaDeudores.setItems(deudores);
        tablaDeudores.setPlaceholder(new Label("No hay deudores pendientes"));

        // Nombre: solo letras, espacios, punto, apóstrofo y guion (máx. 60).
        txtNombre.setTextFormatter(new TextFormatter<String>(cambio ->
                cambio.getControlNewText().matches("[\\p{L} .'-]{0,60}")
                        ? cambio : null));

        // Teléfono: solo dígitos, máximo 10.
        txtTelefono.setTextFormatter(new TextFormatter<String>(cambio ->
                cambio.getControlNewText().matches("\\d{0,10}")
                        ? cambio : null));

        // Monto en pesos: solo números, un punto y hasta 2 decimales.
        txtMonto.setTextFormatter(new TextFormatter<String>(cambio -> {
            cambio.setText(cambio.getText().replace(',', '.'));
            return cambio.getControlNewText()
                    .matches("\\d{0,6}(\\.\\d{0,2})?") ? cambio : null;
        }));

        // Descripción: máximo 120 caracteres.
        txtDescripcion.setTextFormatter(new TextFormatter<String>(cambio ->
                cambio.getControlNewText().length() <= DeudorDAO.DESCRIPCION_MAXIMA
                        ? cambio : null));

        // Al escribir en cualquier campo se limpian los errores.
        for (TextField campo : new TextField[]{
                txtNombre, txtTelefono, txtMonto, txtDescripcion}) {
            campo.textProperty().addListener(
                    (obs, antes, ahora) -> limpiarErrores());
        }

        chkVerPagadas.selectedProperty().addListener(
                (obs, antes, ahora) -> cargarDeudores());

        cargarDeudores();
    }

    // ETIQUETA DE COLOR PARA EL ESTADO
    private void configurarColumnaEstado() {

        colEstado.setCellFactory(col -> new TableCell<Deudor, String>() {

            private final Label etiqueta = new Label();

            @Override
            protected void updateItem(String estado, boolean vacio) {
                super.updateItem(estado, vacio);

                if (vacio || estado == null) {
                    setGraphic(null);
                    return;
                }

                etiqueta.setText(estado);
                etiqueta.setStyle(
                        "Pendiente".equals(estado)
                                ? ESTILO_PENDIENTE : ESTILO_PAGADA);

                setAlignment(Pos.CENTER);
                setGraphic(etiqueta);
            }
        });
    }

    // BOTÓN "YA PAGÓ" EN CADA FILA PENDIENTE
    private void configurarColumnaAccion() {

        colAccion.setCellFactory(col -> new TableCell<Deudor, Void>() {

            private final Button boton = new Button("Ya pagó");

            {
                boton.setStyle(ESTILO_BOTON_PAGO);
                setAlignment(Pos.CENTER);

                boton.setOnAction(e -> {
                    Deudor deudor = getTableView().getItems().get(getIndex());
                    marcarComoPagada(deudor);
                });
            }

            @Override
            protected void updateItem(Void item, boolean vacio) {
                super.updateItem(item, vacio);

                if (vacio || getIndex() < 0
                        || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                    return;
                }

                Deudor deudor = getTableView().getItems().get(getIndex());

                setGraphic("Pendiente".equals(deudor.getEstado())
                        ? boton : null);
            }
        });
    }

    @FXML
    private void guardarDeudor() {

        limpiarErrores();

        String nombre = texto(txtNombre.getText()).trim();
        String telefono = texto(txtTelefono.getText()).trim();
        String textoMonto = texto(txtMonto.getText()).trim();
        String descripcion = texto(txtDescripcion.getText()).trim();

        if (nombre.isEmpty()) {
            mostrarError("Escribe el nombre del cliente.", txtNombre);
            return;
        }

        if (!DeudorDAO.nombreValido(nombre)) {
            mostrarError("El nombre debe empezar con una letra y tener "
                    + "al menos 2 caracteres.", txtNombre);
            return;
        }

        if (!telefono.isEmpty() && !DeudorDAO.telefonoValido(telefono)) {
            mostrarError("El teléfono debe tener 10 dígitos y no puede "
                    + "empezar con 0 ni 1.", txtTelefono);
            return;
        }

        if (textoMonto.isEmpty()) {
            mostrarError("Escribe el monto adeudado en pesos.", txtMonto);
            return;
        }

        BigDecimal monto;

        try {
            monto = new BigDecimal(textoMonto);
        } catch (NumberFormatException ex) {
            mostrarError("El monto no es válido. Ejemplo: 85.50", txtMonto);
            return;
        }

        if (monto.signum() <= 0) {
            mostrarError("El monto debe ser mayor que $0.00.", txtMonto);
            return;
        }

        if (monto.compareTo(DeudorDAO.MONTO_MAXIMO) > 0) {
            mostrarError("El monto máximo es $999,999.99.", txtMonto);
            return;
        }

        try {
            btnGuardar.setDisable(true);
            dao.registrarDeudor(nombre, telefono, monto, descripcion);

            limpiar();
            cargarDeudores();
            mostrarMensaje("Deudor registrado: " + nombre
                    + " debe " + moneda(monto) + ".", false);

        } catch (SQLException | IllegalStateException ex) {
            mostrarMensaje(ex.getMessage(), true);
        } finally {
            btnGuardar.setDisable(false);
        }
    }

    private void marcarComoPagada(Deudor deudor) {

        Alert confirmacion = new Alert(Alert.AlertType.CONFIRMATION);
        confirmacion.setTitle("Confirmar pago");
        confirmacion.setHeaderText(deudor.getNombre()
                + " paga " + moneda(deudor.getMonto()));
        confirmacion.setContentText(
                "La deuda se marcará como pagada. "
                + "Recibe el dinero antes de confirmar.");

        Optional<ButtonType> respuesta = confirmacion.showAndWait();

        if (respuesta.isEmpty() || respuesta.get() != ButtonType.OK) {
            return;
        }

        try {
            dao.marcarComoPagada(deudor.getIdDeudor());
            cargarDeudores();
            mostrarMensaje("La deuda de " + deudor.getNombre()
                    + " quedó saldada.", false);

        } catch (SQLException | IllegalStateException ex) {
            mostrarMensaje(ex.getMessage(), true);
        }
    }

    @FXML
    private void limpiar() {
        txtNombre.clear();
        txtTelefono.clear();
        txtMonto.clear();
        txtDescripcion.clear();
        txtNombre.requestFocus();
    }

    @FXML
    private void cerrar() {
        Stage stage = (Stage) btnCerrar.getScene().getWindow();
        stage.close();
    }

    private void cargarDeudores() {
        try {
            List<Deudor> lista =
                    dao.obtenerDeudores(chkVerPagadas.isSelected());
            deudores.setAll(lista);

            BigDecimal total = BigDecimal.ZERO;
            for (Deudor d : lista) {
                if ("Pendiente".equals(d.getEstado())) {
                    total = total.add(d.getMonto());
                }
            }
            lblTotalAdeudado.setText(moneda(total));

        } catch (SQLException | IllegalStateException ex) {
            mostrarMensaje("Error al cargar los deudores: "
                    + ex.getMessage(), true);
        }
    }

    // ---------------------------------------------------------
    // MENSAJES Y ERRORES EN PANTALLA
    // ---------------------------------------------------------

    private void mostrarError(String mensaje, TextField campo) {
        campo.setStyle(ESTILO_CAMPO_ERROR);
        campo.requestFocus();
        mostrarMensaje(mensaje, true);
    }

    private void mostrarMensaje(String mensaje, boolean error) {
        lblMensaje.setText(mensaje);
        lblMensaje.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; "
                + "-fx-text-fill: " + (error ? "#B71C1C" : "#2E7D32") + ";");
        lblMensaje.setVisible(true);
        lblMensaje.setManaged(true);
    }

    private void limpiarErrores() {
        txtNombre.setStyle("");
        txtTelefono.setStyle("");
        txtMonto.setStyle("");
        txtDescripcion.setStyle("");
        lblMensaje.setVisible(false);
        lblMensaje.setManaged(false);
    }

    private String texto(String valor) {
        return valor == null ? "" : valor;
    }

    private String moneda(BigDecimal importe) {
        return String.format(Locale.US, "$%,.2f", importe);
    }
}