import { useEffect, useState } from "react";
import {
  changeOrderQuantity,
  confirmOrder,
  createOrder,
  fetchHealth,
  fetchMenuItems,
  fetchOrderDetail,
  fetchOrders,
} from "./api/ordersApi";

const INITIAL_FORM = {
  menuItemId: "1",
  companyName: "",
  deliveryDate: "2026-12-18",
  quantity: "10",
};

const STATUS_LABELS = {
  PENDING: "Chờ xác nhận",
  CONFIRMED: "Đã xác nhận",
  DELIVERED: "Đã giao",
  CANCELLED: "Đã huỷ",
};

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

function estimateAddedFee(unitPrice, addedQuantity) {
  if (!Number.isInteger(addedQuantity) || addedQuantity <= 0) return 0;
  const fullBoxes = Math.min(addedQuantity, 10);
  const discountedBoxes = Math.max(addedQuantity - 10, 0);
  return Math.round(unitPrice * fullBoxes + unitPrice * 0.9 * discountedBoxes);
}

export default function App() {
  const [today, setToday] = useState("...");
  const [menuItems, setMenuItems] = useState([]);
  const [orders, setOrders] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState({ status: "", date: "" });
  const [banner, setBanner] = useState(null);
  const [editingOrder, setEditingOrder] = useState(null);
  const [newQuantityInput, setNewQuantityInput] = useState("");
  const [historyDetail, setHistoryDetail] = useState(null);

  async function refreshList(nextFilters = filters) {
    try {
      const [healthData, ordersData] = await Promise.all([fetchHealth(), fetchOrders(nextFilters)]);
      setToday(healthData.today);
      setOrders(ordersData.orders);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList();
    fetchMenuItems()
      .then((data) => setMenuItems(data.menuItems))
      .catch((err) => setBanner({ type: "err", text: err.message }));
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createOrder({ ...form, menuItemId: Number(form.menuItemId), quantity: Number(form.quantity) });
      setBanner({ type: "ok", text: `Đã tạo đơn #${data.order.id}` });
      setForm(INITIAL_FORM);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value };
    setFilters(next);
    refreshList(next);
  }

  async function handleConfirm(orderId) {
    try {
      const data = await confirmOrder(orderId);
      setBanner({ type: "ok", text: `Đã xác nhận đơn #${data.order.id}` });
      await refreshList(filters);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  const canConfirm = (order) =>
    order.status === "PENDING" && today !== "..." && order.deliveryDate >= today;

  const canOpenIncrease = (order) =>
    order.status === "PENDING" || order.status === "CONFIRMED";

  function openIncreaseForm(order) {
    setEditingOrder(order);
    setNewQuantityInput(String(order.quantity + 1));
    setBanner(null);
  }

  async function handleIncreaseSubmit(event) {
    event.preventDefault();
    if (!editingOrder) return;
    const parsed = Number(newQuantityInput);
    try {
      const data = await changeOrderQuantity(editingOrder.id, parsed);
      setBanner({
        type: "ok",
        text: `Đã tăng suất đơn #${data.order.id} lên ${data.order.quantity} suất (phí tăng suất: ${money(data.fee)})`,
      });
      setEditingOrder(null);
      setNewQuantityInput("");
      setHistoryDetail({ order: data.order, history: data.history });
      await refreshList(filters);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleViewHistory(orderId) {
    try {
      const data = await fetchOrderDetail(orderId);
      setHistoryDetail(data);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  const parsedNewQuantity = Number(newQuantityInput);
  const previewAddedBoxes =
    editingOrder && Number.isInteger(parsedNewQuantity) && parsedNewQuantity > editingOrder.quantity
      ? parsedNewQuantity - editingOrder.quantity
      : 0;
  const previewFee = editingOrder
    ? estimateAddedFee(editingOrder.unitPrice, previewAddedBoxes)
    : 0;

  return (
    <div>
      <h1>CateringBox</h1>
      <div className="meta">Đặt suất ăn cho công ty · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo đơn suất ăn</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.menuItemId} onChange={(e) => setForm({ ...form, menuItemId: e.target.value })}>
            {menuItems.map((item) => (
              <option key={item.id} value={item.id}>
                {item.name} ({money(item.unitPrice)}/suất, {item.dailyLimit} suất/ngày)
              </option>
            ))}
          </select>
          <input
            placeholder="Tên công ty"
            value={form.companyName}
            onChange={(e) => setForm({ ...form, companyName: e.target.value })}
          />
          <span />
          <label>
            Ngày giao <input type="date" value={form.deliveryDate} onChange={(e) => setForm({ ...form, deliveryDate: e.target.value })} />
          </label>
          <label>
            Số suất <input type="number" min="5" value={form.quantity} onChange={(e) => setForm({ ...form, quantity: e.target.value })} />
          </label>
          <button type="submit">Tạo đơn</button>
        </form>
      </div>

      <div className="card">
        <div className="filter-row">
          <select value={filters.status} onChange={(e) => changeFilter("status", e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <input
            type="date"
            aria-label="Lọc theo ngày giao"
            value={filters.date}
            onChange={(e) => changeFilter("date", e.target.value)}
          />
          {filters.date && (
            <button type="button" className="secondary" onClick={() => changeFilter("date", "")}>
              Xoá lọc ngày
            </button>
          )}
        </div>
        <table>
          <thead>
            <tr>
              <th>ID</th><th>Món</th><th>Công ty</th><th>Ngày giao</th><th>Số suất</th><th>Tiền suất + tăng suất</th><th>Trạng thái</th><th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {orders.map((order) => (
              <tr key={order.id}>
                <td>{order.id}</td>
                <td>{order.menuItem?.name}</td>
                <td>{order.companyName}</td>
                <td>{order.deliveryDate}</td>
                <td>{order.quantity}</td>
                <td>{money(order.baseAmount + order.addedAmount)}</td>
                <td>{STATUS_LABELS[order.status] || order.status}</td>
                <td className="actions-cell">
                  {canConfirm(order) && (
                    <button type="button" onClick={() => handleConfirm(order.id)}>
                      Xác nhận
                    </button>
                  )}
                  {canOpenIncrease(order) && (
                    <button type="button" className="secondary" onClick={() => openIncreaseForm(order)}>
                      Tăng suất
                    </button>
                  )}
                  <button type="button" className="secondary" onClick={() => handleViewHistory(order.id)}>
                    Xem lịch sử
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {editingOrder && (
        <div className="card">
          <h3>Tăng suất đơn #{editingOrder.id} – {editingOrder.companyName}</h3>
          <div className="meta">
            Món: {editingOrder.menuItem?.name} · Ngày giao: {editingOrder.deliveryDate} · Đơn giá lưu trong đơn: {money(editingOrder.unitPrice)} · Đã tăng: {editingOrder.modifyCount}/2 lần
          </div>
          <form className="filter-row" onSubmit={handleIncreaseSubmit}>
            <label>
              Số suất hiện tại: <strong>{editingOrder.quantity}</strong>
            </label>
            <label>
              Tổng số suất mới{" "}
              <input
                type="number"
                step="1"
                value={newQuantityInput}
                onChange={(e) => setNewQuantityInput(e.target.value)}
              />
            </label>
            <span>
              Số suất thêm: <strong>{previewAddedBoxes}</strong> · Phí dự kiến: <strong>{money(previewFee)}</strong>
            </span>
            <button type="submit">Lưu tăng suất</button>
            <button type="button" className="secondary" onClick={() => setEditingOrder(null)}>
              Đóng
            </button>
          </form>
        </div>
      )}

      {historyDetail && (
        <div className="card">
          <div className="filter-row">
            <h3 style={{ margin: 0 }}>
              Lịch sử tăng suất đơn #{historyDetail.order.id} – {historyDetail.order.companyName}
            </h3>
            <button type="button" className="secondary" onClick={() => setHistoryDetail(null)}>
              Đóng
            </button>
          </div>
          <div className="meta">
            Món: {historyDetail.order.menuItem?.name} · Số suất hiện tại: {historyDetail.order.quantity} · Số lần tăng: {historyDetail.order.modifyCount} · Tổng phí tăng suất: {money(historyDetail.order.addedAmount)}
          </div>
          {historyDetail.history.length === 0 ? (
            <p>Chưa có bản ghi lịch sử tăng suất trong hệ thống.</p>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Lần</th>
                  <th>Số suất cũ</th>
                  <th>Số suất mới</th>
                  <th>Số suất thêm</th>
                  <th>Phí tăng suất</th>
                  <th>Ngày thực hiện</th>
                </tr>
              </thead>
              <tbody>
                {historyDetail.history.map((item, idx) => (
                  <tr key={item.id}>
                    <td>{idx + 1}</td>
                    <td>{item.oldQuantity}</td>
                    <td>{item.newQuantity}</td>
                    <td>{item.addedQuantity}</td>
                    <td>{money(item.fee)}</td>
                    <td>{item.createdAt}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}
    </div>
  );
}
