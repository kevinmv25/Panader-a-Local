package com.panaderialocal.conexion;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public class DeudorDAO {

    public static final BigDecimal MONTO_MAXIMO = new BigDecimal("999999.99");
    public static final int DESCRIPCION_MAXIMA = 120;

    // Nombre: letras (con acentos y ñ), espacios, punto, apóstrofo y guion.
    private static final Pattern NOMBRE =
            Pattern.compile("\\p{L}[\\p{L} .'-]{1,59}");

    // Teléfono de México: 10 dígitos, no empieza con 0 ni 1.
    private static final Pattern TELEFONO_MX =
            Pattern.compile("[2-9]\\d{9}");

    public static boolean nombreValido(String nombre) {
        return nombre != null && NOMBRE.matcher(nombre.trim()).matches();
    }

    public static boolean telefonoValido(String telefono) {
        return telefono != null && TELEFONO_MX.matcher(telefono.trim()).matches();
    }

    // REGISTRAR UN DEUDOR
    public void registrarDeudor(
            String nombre,
            String telefono,
            BigDecimal monto,
            String descripcion) throws SQLException {

        if (!nombreValido(nombre)) {
            throw new SQLException(
                "El nombre solo puede tener letras y espacios (2 a 60 caracteres).");
        }

        if (telefono != null && !telefono.trim().isEmpty()
                && !telefonoValido(telefono)) {
            throw new SQLException(
                "El teléfono debe tener 10 dígitos y no empezar con 0 ni 1.");
        }

        if (monto == null || monto.signum() <= 0) {
            throw new SQLException("El monto debe ser mayor que cero.");
        }

        BigDecimal importe = monto.setScale(2, RoundingMode.HALF_UP);

        if (importe.compareTo(MONTO_MAXIMO) > 0) {
            throw new SQLException("El monto máximo es $999,999.99.");
        }

        if (descripcion != null
                && descripcion.trim().length() > DESCRIPCION_MAXIMA) {
            throw new SQLException(
                "La descripción no puede pasar de " + DESCRIPCION_MAXIMA
                + " caracteres.");
        }

        String sql = """
            INSERT INTO deudores (nombre, telefono, monto, descripcion)
            VALUES (?, ?, ?, ?)
            """;

        try (Connection con = conectar();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, nombre.trim());
            ps.setString(2, vacioANull(telefono));
            ps.setDouble(3, importe.doubleValue());
            ps.setString(4, vacioANull(descripcion));
            ps.executeUpdate();
        }
    }

    // CONSULTAR DEUDORES (pendientes primero)
    public List<Deudor> obtenerDeudores(boolean incluirPagadas)
            throws SQLException {

        List<Deudor> lista = new ArrayList<>();

        String sql = """
            SELECT id_deudor,
                   nombre,
                   telefono,
                   monto,
                   datetime(fecha_deuda, 'localtime') AS fecha,
                   descripcion,
                   estado
            FROM deudores
            """
            + (incluirPagadas ? "" : "WHERE estado = 'Pendiente' ")
            + """
            ORDER BY CASE estado WHEN 'Pendiente' THEN 0 ELSE 1 END,
                     id_deudor DESC
            """;

        try (Connection con = conectar();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                lista.add(new Deudor(
                    rs.getInt("id_deudor"),
                    rs.getString("nombre"),
                    rs.getString("telefono"),
                    BigDecimal.valueOf(rs.getDouble("monto")),
                    rs.getString("fecha"),
                    rs.getString("descripcion"),
                    rs.getString("estado")
                ));
            }
        }

        return lista;
    }

    // MARCAR UNA DEUDA COMO PAGADA
    public void marcarComoPagada(int idDeudor) throws SQLException {

        String sql = """
            UPDATE deudores
            SET estado = 'Pagada'
            WHERE id_deudor = ? AND estado = 'Pendiente'
            """;

        try (Connection con = conectar();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setInt(1, idDeudor);

            if (ps.executeUpdate() == 0) {
                throw new SQLException(
                    "La deuda no existe o ya estaba pagada.");
            }
        }
    }

    private String vacioANull(String texto) {
        return (texto == null || texto.trim().isEmpty())
                ? null : texto.trim();
    }

    private Connection conectar() throws SQLException {

        Connection con = ConexionBD.conectar();

        if (con == null) {
            throw new SQLException("No fue posible conectar con SQLite.");
        }

        return con;
    }

    // MODELO DE DEUDOR
    public static class Deudor {

        private final int idDeudor;
        private final String nombre;
        private final String telefono;
        private final BigDecimal monto;
        private final String fecha;
        private final String descripcion;
        private final String estado;

        public Deudor(int idDeudor, String nombre, String telefono,
                      BigDecimal monto, String fecha,
                      String descripcion, String estado) {

            this.idDeudor = idDeudor;
            this.nombre = nombre;
            this.telefono = telefono;
            this.monto = monto.setScale(2, RoundingMode.HALF_UP);
            this.fecha = fecha;
            this.descripcion = descripcion;
            this.estado = estado;
        }

        public int getIdDeudor() { return idDeudor; }
        public String getNombre() { return nombre; }
        public String getTelefono() { return telefono; }
        public BigDecimal getMonto() { return monto; }
        public String getFecha() { return fecha; }
        public String getDescripcion() { return descripcion; }
        public String getEstado() { return estado; }
    }
}