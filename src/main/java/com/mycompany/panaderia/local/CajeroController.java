
package com.mycompany.panaderia.local;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

import panaderialocal.conexion.PanDAO;

public class CajeroController {
    @FXML private javafx.scene.control.ComboBox<String> cmbPago;
    @FXML private TextField txtRecibido;
    @FXML private TextField txtReferencia;
    @FXML private Button btnFinalizar;

    private static final class DatosCheckout {
        final String nombre, telefono;
        final java.time.LocalDate fecha;
        final boolean completado;
        final BigDecimal adelanto;
        DatosCheckout(String nombre, String telefono, java.time.LocalDate fecha,
                boolean completado, BigDecimal adelanto) {
            this.nombre = nombre;
            this.telefono = telefono;
            this.fecha = fecha;
            this.completado = completado;
            this.adelanto = adelanto;
        }
    }

    @FXML private void finalizarVenta() {
        try {
            if (productosPedido.isEmpty()) {
                mostrarAlerta(Alert.AlertType.WARNING, "Cuenta vacía", "Selecciona productos antes de finalizar.");
                return;
            }
            var lineas = productosPedido.stream().map(d -> new com.panaderialocal.conexion.RegistroPedidosDAO.DetallePedido(
                d.pan.getIdPan(),d.pan.getNombre(),d.cantidad,d.pan.getPrecio())).toList();
            BigDecimal total = com.panaderialocal.conexion.VentasDAO.total(lineas);
            DatosCheckout datos = solicitarDatosCheckout(total, lineas.size());
            if (datos == null) return;

            String estado = datos.completado ? "Completado" : "Pendiente";
            BigDecimal montoCobrado = datos.completado ? total : datos.adelanto;
            String metodo = null;
            BigDecimal recibido = null;
            String referencia = null;
            if (montoCobrado.signum() > 0) {
                metodo = cmbPago.getValue();
                if (!List.of("Efectivo", "Tarjeta", "Transferencia").contains(metodo)) {
                    throw new IllegalArgumentException("Selecciona una forma de pago.");
                }
                if ("Efectivo".equals(metodo)) {
                    recibido = parsearImporte(txtRecibido.getText());
                    if (recibido.compareTo(montoCobrado) < 0) {
                        throw new IllegalArgumentException("El efectivo recibido no cubre el importe que se está cobrando.");
                    }
                } else {
                    referencia = txtReferencia.getText().trim();
                }
            }
            Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION);
            confirmar.setTitle(datos.completado ? "Confirmar venta" : "Confirmar pedido");
            confirmar.setHeaderText(datos.completado
                    ? "Venta inmediata · pagada y entregada · " + moneda(total)
                    : "Guardar pedido pendiente · Adelanto " + moneda(montoCobrado));
            confirmar.setContentText(datos.completado
                    ? "Productos seleccionados: " + lineas.size() + "\nTotal pagado: " + moneda(total)
                      + (recibido != null ? "\nCambio: " + moneda(recibido.subtract(montoCobrado))
                      : "\nConfirma que el pago fue recibido.")
                    : "Cliente: " + datos.nombre + "\nProductos seleccionados: " + lineas.size()
                      + "\nFecha de recogida: " + datos.fecha
                      + (recibido != null ? "\nCambio: " + moneda(recibido.subtract(montoCobrado))
                      : "\nConfirma que el adelanto fue recibido."));
            if(confirmar.showAndWait().orElse(javafx.scene.control.ButtonType.CANCEL)!=javafx.scene.control.ButtonType.OK) return;
            btnFinalizar.setDisable(true);
            int id = new com.panaderialocal.conexion.RegistroPedidosDAO().registrarPedido(
                    datos.nombre, datos.telefono, datos.fecha, estado, "",
                    total.doubleValue(), montoCobrado.doubleValue(), lineas,
                    metodo, recibido, referencia);
            vaciarCuenta(); txtRecibido.clear(); txtReferencia.clear();
            mostrarAlerta(Alert.AlertType.INFORMATION, datos.completado ? "Pedido completado" : "Pedido guardado",
                    "Pedido #" + id + "\nEstado: " + estado + "\nTotal: " + moneda(total)
                    + (datos.completado ? "\nPagado: " + moneda(montoCobrado)
                    : "\nAdelanto: " + moneda(montoCobrado)
                    + "\nSaldo: " + moneda(total.subtract(montoCobrado)))
                    + (datos.completado ? "\nTienes 24 horas para registrar una devolución." : "\nEl pedido queda pendiente de recogida."));
        } catch(Exception e) { mostrarAlerta(Alert.AlertType.ERROR,"No se guardo el pedido", e instanceof NumberFormatException ? "Revisa el importe recibido o la referencia del pago." : e.getMessage()); }
        finally { btnFinalizar.setDisable(false); }
    }

    private DatosCheckout solicitarDatosCheckout(BigDecimal total, int renglones) {
        javafx.scene.control.ButtonType ventaRapida = new javafx.scene.control.ButtonType("Venta inmediata");
        javafx.scene.control.ButtonType pedidoConAdelanto = new javafx.scene.control.ButtonType("Pedido con adelanto");
        Alert tipo = new Alert(Alert.AlertType.CONFIRMATION);
        tipo.setTitle("Finalizar compra");
        tipo.setHeaderText("¿Cómo se entrega este pedido?");
        tipo.setContentText("Productos en la cuenta: " + renglones + "     Total: " + moneda(total)
                + "\nVenta inmediata: se paga y se entrega ahora, sin pedir datos del cliente."
                + "\nPedido con adelanto: queda pendiente y solicita los datos para recogerlo.");
        tipo.getButtonTypes().setAll(ventaRapida, pedidoConAdelanto, javafx.scene.control.ButtonType.CANCEL);
        Tema.aplicar(tipo);
        var tipoElegido = tipo.showAndWait().orElse(javafx.scene.control.ButtonType.CANCEL);
        if (tipoElegido == ventaRapida) {
            return new DatosCheckout("Venta de mostrador", "", java.time.LocalDate.now(), true, total);
        }
        if (tipoElegido != pedidoConAdelanto) return null;

        javafx.scene.control.Dialog<DatosCheckout> dialogo = new javafx.scene.control.Dialog<>();
        dialogo.setTitle("Guardar pedido con adelanto");
        dialogo.setHeaderText(null);
        Label titulo = new Label("Datos del pedido");
        titulo.getStyleClass().add("checkout-titulo");
        Label descripcion = new Label("Los productos ya están en la cuenta. Completa estos datos para guardar el pedido con adelanto.");
        descripcion.setWrapText(true);
        descripcion.getStyleClass().add("checkout-descripcion");
        Label resumenProductos = new Label(renglones + (renglones == 1 ? " producto en la cuenta" : " productos en la cuenta"));
        resumenProductos.getStyleClass().add("checkout-resumen-productos");
        Label totalPedido = new Label(moneda(total));
        totalPedido.getStyleClass().add("checkout-total");
        javafx.scene.layout.HBox resumen = new javafx.scene.layout.HBox(12, resumenProductos, totalPedido);
        resumen.getStyleClass().add("checkout-resumen");
        resumen.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        javafx.scene.layout.HBox.setHgrow(resumenProductos, javafx.scene.layout.Priority.ALWAYS);
        javafx.scene.control.TextField nombre = new javafx.scene.control.TextField();
        nombre.setPromptText("Nombre del cliente");
        nombre.setTextFormatter(formatoNombre());
        javafx.scene.control.TextField telefono = new javafx.scene.control.TextField();
        telefono.setPromptText("Teléfono (opcional)");
        telefono.setTextFormatter(formatoTelefono());
        javafx.scene.control.DatePicker fecha = new javafx.scene.control.DatePicker(java.time.LocalDate.now());
        fecha.setMaxWidth(Double.MAX_VALUE);
        javafx.scene.control.Label ayudaEstado = new javafx.scene.control.Label(
                "El pedido quedará pendiente hasta que el cliente lo recoja. El adelanto debe ser mayor a cero y no puede superar el total.");
        ayudaEstado.setWrapText(true);
        ayudaEstado.getStyleClass().add("checkout-ayuda");
        javafx.scene.control.TextField adelanto = new javafx.scene.control.TextField();
        adelanto.setPromptText("Importe del adelanto");
        adelanto.setTextFormatter(formatoImporte());
        nombre.setMaxWidth(Double.MAX_VALUE);
        telefono.setMaxWidth(Double.MAX_VALUE);
        adelanto.setMaxWidth(Double.MAX_VALUE);
        fecha.setMaxWidth(Double.MAX_VALUE);
        Label etiquetaNombre = new Label("Nombre del cliente");
        Label etiquetaTelefono = new Label("Teléfono");
        Label etiquetaFecha = new Label("Día de recogida");
        Label etiquetaAdelanto = new Label("Cantidad del adelanto");
        for (Label etiqueta : List.of(etiquetaNombre, etiquetaTelefono, etiquetaFecha, etiquetaAdelanto)) {
            etiqueta.getStyleClass().add("checkout-etiqueta");
        }
        javafx.scene.layout.VBox campoNombre = new javafx.scene.layout.VBox(6, etiquetaNombre, nombre);
        javafx.scene.layout.VBox campoTelefono = new javafx.scene.layout.VBox(6, etiquetaTelefono, telefono);
        javafx.scene.layout.VBox campoFecha = new javafx.scene.layout.VBox(6, etiquetaFecha, fecha);
        javafx.scene.layout.VBox campoAdelanto = new javafx.scene.layout.VBox(6, etiquetaAdelanto, adelanto);
        javafx.scene.layout.HBox filaCliente = new javafx.scene.layout.HBox(14, campoNombre, campoTelefono);
        javafx.scene.layout.HBox filaEntrega = new javafx.scene.layout.HBox(14, campoFecha, campoAdelanto);
        for (javafx.scene.layout.VBox campo : List.of(campoNombre, campoTelefono, campoFecha, campoAdelanto)) {
            campo.getStyleClass().add("checkout-campo");
            javafx.scene.layout.HBox.setHgrow(campo, javafx.scene.layout.Priority.ALWAYS);
        }
        javafx.scene.layout.VBox contenido = new javafx.scene.layout.VBox(14,
                titulo, descripcion, resumen, filaCliente, filaEntrega, ayudaEstado);
        contenido.getStyleClass().add("checkout-contenido");
        contenido.setPrefWidth(490);
        dialogo.getDialogPane().setContent(contenido);
        javafx.scene.control.ButtonType guardarPedido = new javafx.scene.control.ButtonType(
                "Guardar pedido", javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        dialogo.getDialogPane().getButtonTypes().setAll(guardarPedido, javafx.scene.control.ButtonType.CANCEL);
        dialogo.getDialogPane().getStyleClass().add("dialogo-devolucion");
        var css = getClass().getResource("/com/mycompany/panaderia/local/estilos/devolucion.css");
        if (css != null) dialogo.getDialogPane().getStylesheets().add(css.toExternalForm());
        javafx.scene.Node aceptar = dialogo.getDialogPane().lookupButton(guardarPedido);
        aceptar.addEventFilter(javafx.event.ActionEvent.ACTION, evento -> {
            String error = null;
            String nombreCliente = nombre.getText() == null ? "" : nombre.getText().trim();
            String telefonoCliente = telefono.getText() == null ? "" : telefono.getText().trim();
            if (nombreCliente.isBlank()) error = "Escribe el nombre del cliente.";
            else if (!nombreCliente.matches("[\\p{L}\\p{M}]+(?:[ .'-][\\p{L}\\p{M}]+)*")) error = "El nombre solo puede contener letras, espacios, apóstrofes o guiones.";
            else if (nombreCliente.length() > 100) error = "El nombre no puede superar 100 caracteres.";
            else if (!telefonoCliente.isBlank() && !telefonoCliente.matches("\\d{10}")) error = "El teléfono debe contener exactamente 10 números y no llevar letras.";
            else if (fecha.getValue() == null) error = "Selecciona el día de recogida.";
            else if (fecha.getValue().isBefore(java.time.LocalDate.now())) error = "La fecha de recogida no puede ser anterior a hoy.";
            else {
                try {
                    BigDecimal monto = parsearImporte(adelanto.getText());
                    if (monto.signum() <= 0 || monto.compareTo(total) > 0) error = "El adelanto debe ser mayor a cero y no superar el total.";
                } catch (RuntimeException ex) { error = "Escribe un adelanto válido con máximo dos decimales."; }
            }
            if (error == null) {
                BigDecimal aCobrar = parsearImporte(adelanto.getText());
                if (aCobrar.signum() > 0 && !List.of("Efectivo", "Tarjeta", "Transferencia").contains(cmbPago.getValue())) {
                    error = "Selecciona una forma de pago.";
                } else if (aCobrar.signum() > 0 && "Efectivo".equals(cmbPago.getValue())) {
                    try {
                        BigDecimal efectivo = parsearImporte(txtRecibido.getText());
                        if (efectivo.compareTo(aCobrar) < 0) error = "El efectivo recibido debe cubrir el total o el adelanto seleccionado.";
                    } catch (RuntimeException ex) { error = "Introduce cuánto efectivo recibiste."; }
                } else if (aCobrar.signum() > 0 && (txtReferencia.getText() == null || txtReferencia.getText().isBlank())) {
                    error = "Indica la referencia del pago o adelanto confirmado.";
                }
            }
            if (error != null) {
                evento.consume();
                Alert alerta = new Alert(Alert.AlertType.WARNING, error, javafx.scene.control.ButtonType.OK);
                alerta.initOwner(dialogo.getDialogPane().getScene().getWindow());
                alerta.showAndWait();
            }
        });
        dialogo.setResultConverter(b -> {
            if (b != guardarPedido) return null;
                    return new DatosCheckout(nombre.getText().trim(), telefono.getText().trim(),
                    fecha.getValue(), false, parsearImporte(adelanto.getText()));
        });
        dialogo.initOwner(btnFinalizar.getScene().getWindow());
        dialogo.initModality(Modality.WINDOW_MODAL);
        return dialogo.showAndWait().orElse(null);
    }

    private BigDecimal parsearImporte(String texto) {
        return new BigDecimal(texto.trim().replace(",", ".")).setScale(2, RoundingMode.UNNECESSARY);
    }

    private static javafx.scene.control.TextFormatter<String> formatoNombre() {
        return new javafx.scene.control.TextFormatter<>(cambio ->
                cambio.getControlNewText().length() <= 100
                && cambio.getControlNewText().matches("[\\p{L}\\p{M} .'-]*")
                        ? cambio : null);
    }

    private static javafx.scene.control.TextFormatter<String> formatoTelefono() {
        return new javafx.scene.control.TextFormatter<>(cambio ->
                cambio.getControlNewText().length() <= 10
                && cambio.getControlNewText().matches("\\d*")
                        ? cambio : null);
    }

    private static javafx.scene.control.TextFormatter<String> formatoImporte() {
        return new javafx.scene.control.TextFormatter<>(cambio ->
                cambio.getControlNewText().matches("\\d{0,9}([.,]\\d{0,2})?")
                        ? cambio : null);
    }


    // BOTONES PRINCIPALES
    @FXML private Button btnSalir;
    @FXML private Button btnEditarPedido;
    @FXML private Button btnDevolucion;
    @FXML private Button btnDeudores;    

    // PRODUCTOS
    @FXML private FlowPane contenedorPanes;
    @FXML private TextField txtBuscarProducto;
    @FXML private Label lblPrecio1;

    // TABLAS: COMPATIBILIDAD CON AMBOS FXML
    @FXML private TableView<DetalleVenta> tablaPedido;
    @FXML private TableView<DetalleVenta> tablaCuenta;

    @FXML private TableColumn<DetalleVenta, String> colProducto;
    @FXML private TableColumn<DetalleVenta, String> colCantidad;
    @FXML private TableColumn<DetalleVenta, String> colSubtotal;

    // TOTALES
    @FXML private Label lblTotal;
    @FXML private Label lblTotalCuenta;

    // CONTROLES DE CUENTA
    @FXML private Button btnQuitarUno;
    @FXML private Button btnVaciarCuenta;

    private static final int CANTIDAD_MAXIMA = 9999;

    private final PanDAO panDAO = new PanDAO();

    private List<Pan> panes = new ArrayList<>();

    private final ObservableList<DetalleVenta> productosPedido =
            FXCollections.observableArrayList();

    private final Map<Integer, DetalleVenta> seleccionados =
            new LinkedHashMap<>();

    // INICIALIZAR PANTALLA
    @FXML
    public void initialize() {

        if(cmbPago!=null) {
            cmbPago.getItems().setAll("Efectivo","Tarjeta","Transferencia"); cmbPago.setValue("Efectivo");
            if (txtRecibido != null) txtRecibido.setTextFormatter(formatoImporte());
            txtReferencia.setDisable(true);
            cmbPago.valueProperty().addListener((o,a,b)-> { txtRecibido.setDisable(!"Efectivo".equals(b));txtReferencia.setDisable("Efectivo".equals(b)); });
        }
        configurarTabla();
        cargarPanesDinamicos();

        // BUSCAR PRODUCTOS
        if (txtBuscarProducto != null) {
            txtBuscarProducto.textProperty().addListener(
                (obs, anterior, nuevo) -> mostrarPanes(nuevo)
            );
        }

        // SALIR
        if (btnSalir != null) {
            btnSalir.setOnAction(e -> {
                try {
                    App.mostrar("Login");
                } catch (IOException ex) {
                    ex.printStackTrace();
                }
            });
        }

        // EDITAR PEDIDOS
        if (btnEditarPedido != null) {
            btnEditarPedido.setOnAction(
                e -> abrirGestionPedidos()
            );
        }

        // DEVOLUCIONES
        if (btnDevolucion != null) {
            btnDevolucion.setOnAction(
                e -> abrirDevolucion()
            );
        }
        
                // DEUDORES
        if (btnDeudores != null) {
            btnDeudores.setOnAction(e -> abrirDeudores());
        }
        

        
        // QUITAR UNA PIEZA
        if (btnQuitarUno != null) {
            btnQuitarUno.setOnAction(
                e -> quitarUno()
            );
        }

        // VACIAR CUENTA
        if (btnVaciarCuenta != null) {
            btnVaciarCuenta.setOnAction(
                e -> vaciarCuenta()
            );
        }

        actualizarTotal();
    }

    // OBTENER TABLA DISPONIBLE
    private TableView<DetalleVenta> obtenerTabla() {

        if (tablaPedido != null) {
            return tablaPedido;
        }

        return tablaCuenta;
    }

    // CONFIGURAR TABLA
    private void configurarTabla() {

        if (colProducto != null) {
            colProducto.setCellValueFactory(dato ->
                new ReadOnlyStringWrapper(
                    dato.getValue().getPan().getNombre() + " " + moneda(BigDecimal.valueOf(dato.getValue().getPan().getPrecio()))
                )
            );
        }

        if (colCantidad != null) {
            colCantidad.setCellValueFactory(dato ->
                new ReadOnlyStringWrapper(
                    String.valueOf(
                        dato.getValue().getCantidad()
                    )
                )
            );
        }

        if (colSubtotal != null) {
            colSubtotal.setCellValueFactory(dato ->
                new ReadOnlyStringWrapper(
                    moneda(dato.getValue().getSubtotal())
                )
            );
        }

        if (tablaPedido != null) {
            tablaPedido.setItems(productosPedido);
            tablaPedido.setPlaceholder(
                new Label("Selecciona panes con los botones +")
            );
        }

        if (tablaCuenta != null) {
            tablaCuenta.setItems(productosPedido);
            tablaCuenta.setPlaceholder(
                new Label("Selecciona un pan para agregarlo")
            );
        }

        actualizarTotal();
    }

    // CARGAR PANES DESDE LA BASE DE DATOS
    private void cargarPanesDinamicos() {

        try {

            panes = panDAO.obtenerPanes();

            if (panes == null) {
                panes = new ArrayList<>();
            }

            mostrarPanes("");

        } catch (Exception ex) {

            panes = new ArrayList<>();

            mostrarAlerta(
                Alert.AlertType.ERROR,
                "Error al cargar los panes",
                ex.getMessage()
            );
        }
    }

    // MOSTRAR PRODUCTOS Y FILTRAR BUSQUEDA
    private void mostrarPanes(String filtro) {

        if (contenedorPanes == null) {
            return;
        }

        contenedorPanes.getChildren().clear();

        String busqueda = filtro == null
                ? ""
                : filtro.trim().toLowerCase(Locale.ROOT);

        for (Pan pan : panes) {

            if (pan.getNombre() != null &&
                pan.getNombre().toLowerCase(Locale.ROOT)
                    .contains(busqueda)) {

                contenedorPanes.getChildren().add(
                    crearTarjetaPan(pan)
                );
            }
        }
    }

    // CREAR TARJETA DE CADA PAN
    private VBox crearTarjetaPan(Pan pan) {

        VBox tarjeta = new VBox(8);

        tarjeta.setAlignment(Pos.CENTER);
        tarjeta.setPrefSize(165, 285);
        tarjeta.setPadding(new Insets(8.5));

        tarjeta.setStyle(
            "-fx-background-color: #FFFFFF;" +
            "-fx-background-radius: 12;" +
            "-fx-border-color: #E9BD6B;" +
            "-fx-border-radius: 12;"
        );

        tarjeta.setCursor(Cursor.HAND);

        // IMAGEN
        ImageView imagen = new ImageView();

        imagen.setFitWidth(110);
        imagen.setFitHeight(75);
        imagen.setPreserveRatio(true);

        Image foto = ImagenesCatalogo.cargar(pan.getFoto(), pan.getNombre(), 110, 75);

        if (foto != null) {
            imagen.setImage(foto);
        }

        // NOMBRE
        Label lblNombre = new Label(pan.getNombre());

        lblNombre.setAlignment(Pos.CENTER);
        lblNombre.setWrapText(true);

        lblNombre.setStyle(
            "-fx-font-family: Georgia;" +
            "-fx-font-weight: bold;" +
            "-fx-font-size: 13px;" +
            "-fx-text-fill: #422817;"
        );

        // PRECIO
        Label lblPrecio = new Label(
            moneda(BigDecimal.valueOf(pan.getPrecio()))
        );

        lblPrecio.setStyle(
            "-fx-font-weight: bold;" +
            "-fx-font-size: 12px;" +
            "-fx-text-fill: #D97706;"
        );

        // CONTROLES + Y -
        HBox controles = new HBox(8);
        controles.setAlignment(Pos.CENTER);

        Button btnMenos = new Button("-");

        btnMenos.setPrefSize(30, 25);
        btnMenos.setStyle(
            "-fx-background-color: #E9BD6B;" +
            "-fx-text-fill: #422817;" +
            "-fx-font-weight: bold;"
        );

        Label lblCantidad = new Label(
            String.valueOf(obtenerCantidad(pan))
        );

        lblCantidad.setStyle(
            "-fx-font-weight: bold;" +
            "-fx-font-size: 13px;" +
            "-fx-text-fill: #422817;"
        );

        Button btnMas = new Button("+");

        btnMas.setPrefSize(30, 25);
        btnMas.setStyle(
            "-fx-background-color: #422817;" +
            "-fx-text-fill: white;" +
            "-fx-font-weight: bold;"
        );

        // AGREGAR PRODUCTO
        btnMas.setOnAction(e -> {

            cambiarCantidad(pan, 1);

            lblCantidad.setText(
                String.valueOf(obtenerCantidad(pan))
            );
        });

        // DISMINUIR PRODUCTO
        btnMenos.setOnAction(e -> {

            cambiarCantidad(pan, -1);

            lblCantidad.setText(
                String.valueOf(obtenerCantidad(pan))
            );
        });

        // PERMITIR AGREGAR AL PULSAR LA TARJETA
        tarjeta.setOnMouseClicked(event -> {

            Node origen = event.getTarget() instanceof Node
                    ? (Node) event.getTarget()
                    : null;

            // EVITAR SUMAR DOS VECES AL PULSAR UN BOTON
            while (origen != null && origen != tarjeta) {

                if (origen instanceof Button || origen instanceof TextField) {
                    return;
                }

                origen = origen.getParent();
            }

            cambiarCantidad(pan, 1);

            lblCantidad.setText(
                String.valueOf(obtenerCantidad(pan))
            );
        });

        controles.getChildren().addAll(
            btnMenos,
            lblCantidad,
            btnMas
        );

        TextField piezas = new TextField();
        piezas.setPromptText("Cantidad de piezas");
        piezas.setMaxWidth(145);
        piezas.setAlignment(Pos.CENTER);
        piezas.setPrefHeight(30);
        piezas.setStyle("-fx-background-color: #FFF8EC; -fx-border-color: #E9BD6B; -fx-background-radius: 8; -fx-border-radius: 8; -fx-text-fill: #422817; -fx-font-size: 12px;");
        Button agregar = new Button("Agregar cantidad");
        agregar.setMaxWidth(145);
        agregar.setPrefHeight(32);
        agregar.setCursor(Cursor.HAND);
        String estiloAgregar = "-fx-text-fill: #FFF8EC; -fx-font-weight: bold; -fx-font-size: 12px; -fx-background-radius: 8; -fx-border-radius: 8; -fx-border-color: #E9BD6B;";
        agregar.setStyle(estiloAgregar + "-fx-background-color: #422817;");
        agregar.setOnMouseEntered(e -> agregar.setStyle(estiloAgregar + "-fx-background-color: #6B4A2E;"));
        agregar.setOnMouseExited(e -> agregar.setStyle(estiloAgregar + "-fx-background-color: #422817;"));
        agregar.setOnAction(e -> {
            try {
                int n=Integer.parseInt(piezas.getText().trim());
                if(n<1 || n+obtenerCantidad(pan)>CANTIDAD_MAXIMA) throw new NumberFormatException();
                cambiarCantidad(pan,n); actualizarTarjetas();
            } catch(NumberFormatException ex) {mostrarAlerta(Alert.AlertType.WARNING,"Cantidad invalida","Introduce de 1 a 9999 piezas, sin superar el limite por pan.");}
        });
        piezas.setOnAction(e -> agregar.fire());
        tarjeta.getChildren().addAll(
            imagen,
            lblNombre,
            lblPrecio,
            controles, piezas, agregar
        );
        if(foto == null) {
            Label sinFoto = new Label("Imagen pendiente");
            sinFoto.setMinHeight(75);
            sinFoto.setStyle("-fx-text-fill: #9A7955; -fx-font-size: 11px;");
            tarjeta.getChildren().set(0, sinFoto);
        }

        return tarjeta;
    }

    // OBTENER CANTIDAD ACTUAL
    private int obtenerCantidad(Pan pan) {

        DetalleVenta detalle =
                seleccionados.get(pan.getIdPan());

        return detalle == null
                ? 0
                : detalle.getCantidad();
    }

    // AUMENTAR O DISMINUIR CANTIDAD
    private void cambiarCantidad(Pan pan, int cambio) {

        if (!Double.isFinite(pan.getPrecio()) ||
            pan.getPrecio() <= 0) {

            mostrarAlerta(
                Alert.AlertType.WARNING,
                "Precio inválido",
                "El producto tiene un precio inválido."
            );

            return;
        }

        int id = pan.getIdPan();

        DetalleVenta detalle = seleccionados.get(id);

        int cantidadActual = detalle == null
                ? 0
                : detalle.getCantidad();

        if (cambio > 0 &&
            cantidadActual >= CANTIDAD_MAXIMA) {

            mostrarAlerta(
                Alert.AlertType.WARNING,
                "Cantidad máxima",
                "Solo se permiten " + CANTIDAD_MAXIMA +
                " piezas por producto."
            );

            return;
        }

        int cantidadNueva = Math.max(
            0,
            Math.min(
                CANTIDAD_MAXIMA,
                cantidadActual + cambio
            )
        );

        if (cantidadNueva == 0) {

            if (detalle != null) {
                productosPedido.remove(detalle);
                seleccionados.remove(id);
            }

        } else if (detalle == null) {

            // NUEVO PRODUCTO
            DetalleVenta nuevo = new DetalleVenta(
                pan,
                cantidadNueva
            );

            seleccionados.put(id, nuevo);
            productosPedido.add(nuevo);

        } else {

            // ACTUALIZAR PRODUCTO EXISTENTE
            detalle.setCantidad(cantidadNueva);
        }

        // ACTUALIZAR TABLAS
        if (tablaPedido != null) {
            tablaPedido.refresh();
        }

        if (tablaCuenta != null) {
            tablaCuenta.refresh();
        }

        actualizarTotal();
    }

    // QUITAR UNA PIEZA DE LA CUENTA
    private void quitarUno() {

        TableView<DetalleVenta> tabla = obtenerTabla();

        if (tabla == null) {
            return;
        }

        DetalleVenta seleccionado =
                tabla.getSelectionModel().getSelectedItem();

        if (seleccionado == null) {

            mostrarAlerta(
                Alert.AlertType.WARNING,
                "Producto requerido",
                "Selecciona un producto de la cuenta."
            );

            return;
        }

        cambiarCantidad(
            seleccionado.getPan(),
            -1
        );

        // ACTUALIZAR CANTIDADES EN TARJETAS
        actualizarTarjetas();
    }

    // VACIAR CUENTA COMPLETA
    private void vaciarCuenta() {

        productosPedido.clear();
        seleccionados.clear();

        actualizarTotal();
        actualizarTarjetas();
    }

    // ACTUALIZAR LAS TARJETAS DE PANES
    private void actualizarTarjetas() {

        String filtro = txtBuscarProducto == null
                ? ""
                : txtBuscarProducto.getText();

        mostrarPanes(filtro);
    }

    // CALCULAR TOTAL
    private void actualizarTotal() {

        BigDecimal total = BigDecimal.ZERO;

        for (DetalleVenta detalle : productosPedido) {

            total = total.add(
                detalle.getSubtotal()
            );
        }

        String textoTotal = moneda(total);

        if (lblTotal != null) {
            lblTotal.setText(textoTotal);
        }

        if (lblTotalCuenta != null) {
            lblTotalCuenta.setText(textoTotal);
        }
    }

    // FORMATO DE MONEDA
    private String moneda(BigDecimal importe) {

        return String.format(
            Locale.US,
            "$%.2f",
            importe
        );
    }

    // ABRIR GESTION DE PEDIDOS
    @FXML private void abrirGestionPedidos() {

        try {

            FXMLLoader loader = new FXMLLoader(
                getClass().getResource(
                    "/com/mycompany/panaderia/local/editarpedido.fxml"
                )
            );

            Parent root = loader.load();

            Stage ventana = new Stage();

            ventana.initModality(
                Modality.APPLICATION_MODAL
            );

            ventana.setTitle("Gestión de pedidos");

            ventana.setScene(
                new Scene(root, Math.min(1280, javafx.stage.Screen.getPrimary().getVisualBounds().getWidth() - 48), Math.min(760, javafx.stage.Screen.getPrimary().getVisualBounds().getHeight() - 64))
            );

            ventana.showAndWait();

        } catch (IOException e) {

            mostrarAlerta(
                Alert.AlertType.ERROR,
                "Error",
                "No se pudo abrir la gestión de pedidos."
            );

            e.printStackTrace();
        }
    }

    @FXML private void abrirPedidosAdelantos() {
        PedidosAdelantosController.abrir(btnFinalizar != null ? btnFinalizar.getScene().getWindow() : null);
    }

    // ABRIR DEVOLUCIONES
    private void abrirDevolucion() {

        try {

            FXMLLoader loader = new FXMLLoader(
                getClass().getResource("devolucion.fxml")
            );

            Parent root = loader.load();

            Stage ventana = new Stage();

            ventana.initModality(
                Modality.APPLICATION_MODAL
            );

            ventana.setTitle("Devolución / Reembolso");

            ventana.setScene(
                new Scene(root, 850, 700)
            );

            ventana.setResizable(true);
            ventana.showAndWait();

        } catch (IOException e) {

            mostrarAlerta(
                Alert.AlertType.ERROR,
                "Error",
                "No se pudo abrir la pantalla de devoluciones."
            );

            e.printStackTrace();
        }
    }
    
    
        // ABRIR REGISTRO DE DEUDORES
    private void abrirDeudores() {

        try {

            FXMLLoader loader = new FXMLLoader(
                getClass().getResource("deudores.fxml")
            );

            Parent root = loader.load();

            Stage ventana = new Stage();
            ventana.initModality(Modality.APPLICATION_MODAL);
            ventana.setTitle("Registro de deudores");
            ventana.setScene(new Scene(root, 850, 650));
            ventana.setResizable(true);
            ventana.showAndWait();

        } catch (IOException e) {

            mostrarAlerta(
                Alert.AlertType.ERROR,
                "Error",
                "No se pudo abrir el registro de deudores."
            );

            e.printStackTrace();
        }
    }
    
    // MOSTRAR ALERTAS
    private void mostrarAlerta(
            Alert.AlertType tipo,
            String titulo,
            String mensaje) {

        Alert alerta = new Alert(tipo);

        alerta.setTitle(titulo);
        alerta.setHeaderText(null);
        alerta.setContentText(mensaje);

        alerta.showAndWait();
    }

    // MODELO INTERNO DE PRODUCTO EN LA CUENTA
    private static class DetalleVenta {

        private final Pan pan;
        private int cantidad;

        public DetalleVenta(Pan pan, int cantidad) {

            this.pan = pan;
            this.cantidad = cantidad;
        }

        public Pan getPan() {
            return pan;
        }

        public int getCantidad() {
            return cantidad;
        }

        public void setCantidad(int cantidad) {
            this.cantidad = cantidad;
        }

        public BigDecimal getSubtotal() {

            return BigDecimal.valueOf(pan.getPrecio())
                    .multiply(BigDecimal.valueOf(cantidad))
                    .setScale(
                        2,
                        RoundingMode.HALF_UP
                    );
        }
    }
}
   
