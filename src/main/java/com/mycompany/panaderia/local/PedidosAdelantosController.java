package com.mycompany.panaderia.local;

import com.panaderialocal.conexion.RegistroPedidosDAO;
import com.panaderialocal.conexion.RegistroPedidosDAO.PedidoReciente;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

/** Consulta de solo lectura para pedidos y adelantos. */
public final class PedidosAdelantosController {
    private PedidosAdelantosController() { }

    public static void abrir(Window propietario) {
        Stage ventana = new Stage();
        ventana.setTitle("Pedidos y adelantos - El Lirio Rojo");
        ventana.initModality(Modality.APPLICATION_MODAL);
        if (propietario != null) ventana.initOwner(propietario);

        Label titulo = new Label("Pedidos y adelantos");
        titulo.getStyleClass().add("dv-titulo");
        Label subtitulo = new Label("Consulta los pedidos registrados, su fecha de recogida y los adelantos que dejó cada cliente.");
        subtitulo.getStyleClass().add("dv-subtitulo");
        Button cerrar = new Button("Regresar");
        cerrar.getStyleClass().add("dv-btn-secundario");
        cerrar.setOnAction(e -> ventana.close());
        Region espacio = new Region();
        HBox.setHgrow(espacio, javafx.scene.layout.Priority.ALWAYS);
        HBox encabezado = new HBox(14, new VBox(2, titulo, subtitulo), espacio, cerrar);
        encabezado.setAlignment(Pos.CENTER_LEFT);
        encabezado.setPadding(new Insets(18, 34, 8, 34));

        Label totalPedidos = new Label("0");
        Label pendientes = new Label("0");
        Label totalAdelantos = new Label("$0.00");
        HBox tarjetas = new HBox(16,
                tarjeta("#", "Pedidos registrados", totalPedidos, true),
                tarjeta("…", "Pendientes de recoger", pendientes, false),
                tarjeta("$", "Adelantos recibidos", totalAdelantos, false));
        tarjetas.setPadding(new Insets(4, 34, 4, 34));

        TableView<PedidoReciente> tabla = new TableView<>();
        tabla.getStyleClass().add("dv-tabla");
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tabla.setPlaceholder(new Label("Todavía no hay pedidos registrados."));
        agregarColumna(tabla, "Pedido", 82, p -> "#" + p.getIdPedido());
        agregarColumna(tabla, "Cliente", 150, PedidoReciente::getCliente);
        agregarColumna(tabla, "Teléfono", 120, p -> p.getTelefono() == null || p.getTelefono().isBlank() ? "—" : p.getTelefono());
        agregarColumna(tabla, "Recoger", 118, PedidoReciente::getFechaEntrega);
        agregarColumna(tabla, "Estado", 120, PedidoReciente::getEstado);
        agregarColumna(tabla, "Total", 105, p -> moneda(p.getTotal()));
        agregarColumna(tabla, "Adelanto", 115, p -> "Completado".equalsIgnoreCase(p.getEstado())
                || "Entregado".equalsIgnoreCase(p.getEstado()) ? "Pagado completo"
                : p.getAdelanto() > 0 ? moneda(p.getAdelanto()) : "No dejó");
        agregarColumna(tabla, "Saldo", 105, p -> moneda(p.getSaldo()));

        Label encabezadoTabla = new Label("Pedidos registrados");
        encabezadoTabla.getStyleClass().add("dv-panel-titulo");
        Button actualizar = new Button("Actualizar lista");
        actualizar.getStyleClass().add("dv-btn-acento");
        HBox barra = new HBox(12, encabezadoTabla, espacioFlexible(), actualizar);
        barra.setAlignment(Pos.CENTER_LEFT);
        VBox panel = new VBox(12, barra, tabla);
        panel.getStyleClass().addAll("dv-panel", "dv-panel-cuerpo");
        VBox.setVgrow(tabla, javafx.scene.layout.Priority.ALWAYS);
        VBox contenido = new VBox(12, encabezado, tarjetas, panel);
        VBox.setVgrow(panel, javafx.scene.layout.Priority.ALWAYS);
        contenido.getStyleClass().add("devolucion-root");
        Scene escena = new Scene(contenido, 1080, 720);
        var css = PedidosAdelantosController.class.getResource("/com/mycompany/panaderia/local/estilos/devolucion.css");
        if (css != null) escena.getStylesheets().add(css.toExternalForm());
        ventana.setScene(escena);
        actualizar.setOnAction(e -> cargar(tabla, totalPedidos, pendientes, totalAdelantos));
        cargar(tabla, totalPedidos, pendientes, totalAdelantos);
        ventana.showAndWait();
    }

    private static HBox tarjeta(String icono, String etiqueta, Label valor, boolean principal) {
        Label simbolo = new Label(icono);
        simbolo.getStyleClass().add(principal ? "dv-kpi-icono-primaria" : "dv-kpi-icono-acento");
        Label texto = new Label(etiqueta);
        texto.getStyleClass().add(principal ? "dv-kpi-etiqueta-primaria" : "dv-kpi-etiqueta");
        valor.getStyleClass().add(principal ? "dv-kpi-valor-claro" : "dv-kpi-valor");
        VBox datos = new VBox(4, texto, valor);
        HBox tarjeta = new HBox(14, simbolo, datos);
        tarjeta.setAlignment(Pos.CENTER_LEFT);
        tarjeta.setMaxWidth(Double.MAX_VALUE);
        tarjeta.getStyleClass().add(principal ? "dv-kpi-primaria" : "dv-kpi");
        HBox.setHgrow(tarjeta, javafx.scene.layout.Priority.ALWAYS);
        return tarjeta;
    }

    private static Region espacioFlexible() {
        Region r = new Region();
        HBox.setHgrow(r, javafx.scene.layout.Priority.ALWAYS);
        return r;
    }

    private static void agregarColumna(TableView<PedidoReciente> tabla, String titulo,
            double ancho, java.util.function.Function<PedidoReciente, String> valor) {
        TableColumn<PedidoReciente, String> columna = new TableColumn<>(titulo);
        columna.setPrefWidth(ancho);
        columna.setCellValueFactory(c -> new ReadOnlyStringWrapper(valor.apply(c.getValue())));
        tabla.getColumns().add(columna);
    }

    private static void cargar(TableView<PedidoReciente> tabla, Label total,
            Label pendientes, Label adelantos) {
        try {
            List<PedidoReciente> pedidos = new RegistroPedidosDAO().obtenerTodosLosPedidos();
            tabla.setItems(FXCollections.observableArrayList(pedidos));
            total.setText(String.valueOf(pedidos.size()));
            pendientes.setText(String.valueOf(pedidos.stream().filter(p -> "Pendiente".equalsIgnoreCase(p.getEstado())).count()));
            adelantos.setText(moneda(pedidos.stream()
                    .filter(p -> "Pendiente".equalsIgnoreCase(p.getEstado()))
                    .mapToDouble(PedidoReciente::getAdelanto).sum()));
        } catch (SQLException e) {
            Alert alerta = new Alert(Alert.AlertType.ERROR);
            alerta.setTitle("No se pudieron cargar los pedidos");
            alerta.setHeaderText(null);
            alerta.setContentText(e.getMessage());
            alerta.showAndWait();
        }
    }

    private static String moneda(double cantidad) {
        return String.format(Locale.US, "$%.2f", cantidad);
    }
}
