import React, { useEffect, useMemo, useState, useRef, useCallback } from 'react';
import client from './api/client';

const emptyAddress = () => ({
  addressLine1: '',
  addressLine2: '',
  cityId: '',
  countryId: ''
});

const emptyCustomer = () => ({
  name: '',
  dateOfBirth: '',
  nicNumber: '',
  mobileNumbers: [''],
  addresses: [emptyAddress()],
  familyMemberIds: []
});

function toFormState(customer) {
  return {
    name: customer.name,
    dateOfBirth: customer.dateOfBirth,
    nicNumber: customer.nicNumber,
    mobileNumbers: customer.mobileNumbers.length > 0 ? customer.mobileNumbers : [''],
    addresses: customer.addresses.length > 0
      ? customer.addresses.map((address) => ({
        addressLine1: address.addressLine1,
        addressLine2: address.addressLine2 || '',
        cityId: address.cityId,
        countryId: address.countryId
      }))
      : [emptyAddress()],
    familyMemberIds: customer.familyMembers.map((member) => member.id)
  };
}

function App() {
  const [customers, setCustomers] = useState([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [currentPage, setCurrentPage] = useState(0);
  const [pageSize] = useState(100);
  const [countries, setCountries] = useState([]);
  const [citiesByCountry, setCitiesByCountry] = useState({});
  const [selectedCustomer, setSelectedCustomer] = useState(null);
  const [form, setForm] = useState(emptyCustomer());
  const [editingId, setEditingId] = useState(null);
  const [bulkFile, setBulkFile] = useState(null);
  const [bulkJob, setBulkJob] = useState(null);
  const [query, setQuery] = useState('');
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const pollRef = useRef(null);
  const searchTimerRef = useRef(null);

  useEffect(() => {
    loadInitialData();
    return () => {
      if (pollRef.current) clearInterval(pollRef.current);
      if (searchTimerRef.current) clearTimeout(searchTimerRef.current);
    };
  }, []);

  async function loadInitialData() {
    try {
      const [customersResponse, countriesResponse] = await Promise.all([
        client.get('/customers', { params: { page: 0, size: pageSize, search: '' } }),
        client.get('/master-data/countries')
      ]);
      setCustomers(customersResponse.data.content);
      setTotalElements(customersResponse.data.totalElements);
      setTotalPages(customersResponse.data.totalPages);
      setCurrentPage(0);
      setCountries(countriesResponse.data);
      if (countriesResponse.data.length > 0) {
        await loadCities(countriesResponse.data[0].id);
      }
    } catch (exception) {
      setError(readError(exception));
    }
  }

  const fetchCustomers = useCallback(async (page, search) => {
    try {
      const response = await client.get('/customers', { params: { page, size: pageSize, search: search || '' } });
      setCustomers(response.data.content);
      setTotalElements(response.data.totalElements);
      setTotalPages(response.data.totalPages);
      setCurrentPage(page);
    } catch (exception) {
      setError(readError(exception));
    }
  }, [pageSize]);

  async function refreshCustomers() {
    await fetchCustomers(currentPage, query);
  }

  function handleSearchChange(value) {
    setQuery(value);
    if (searchTimerRef.current) clearTimeout(searchTimerRef.current);
    searchTimerRef.current = setTimeout(() => {
      fetchCustomers(0, value);
    }, 400);
  }

  function handlePageChange(newPage) {
    if (newPage >= 0 && newPage < totalPages) {
      fetchCustomers(newPage, query);
    }
  }

  async function loadCities(countryId) {
    if (!countryId || citiesByCountry[countryId]) {
      return;
    }
    const response = await client.get('/master-data/cities', { params: { countryId } });
    setCitiesByCountry((current) => ({ ...current, [countryId]: response.data }));
  }

  async function handleSelectCustomer(customerId) {
    try {
      setError('');
      setMessage('');
      const response = await client.get(`/customers/${customerId}`);
      setSelectedCustomer(response.data);
      setEditingId(response.data.id);
      setForm(toFormState(response.data));
      for (const address of response.data.addresses) {
        await loadCities(address.countryId);
      }
    } catch (exception) {
      setError(readError(exception));
    }
  }

  async function handleDeleteCustomer(customerId) {
    if (!window.confirm('Delete this customer record permanently from the database?')) {
      return;
    }
    setLoading(true);
    setError('');
    setMessage('');
    try {
      await client.delete(`/customers/${customerId}`);
      setMessage('Customer deleted successfully.');
      if (editingId === customerId) {
        resetForm();
      }
      await refreshCustomers();
    } catch (exception) {
      setError(readError(exception));
    } finally {
      setLoading(false);
    }
  }

  function resetForm() {
    setSelectedCustomer(null);
    setEditingId(null);
    setForm(emptyCustomer());
  }

  function updateField(name, value) {
    setForm((current) => ({ ...current, [name]: value }));
  }

  function updateMobileNumber(index, value) {
    setForm((current) => {
      const mobileNumbers = [...current.mobileNumbers];
      mobileNumbers[index] = value;
      return { ...current, mobileNumbers };
    });
  }

  function addMobileNumber() {
    setForm((current) => ({ ...current, mobileNumbers: [...current.mobileNumbers, ''] }));
  }

  function removeMobileNumber(index) {
    setForm((current) => ({
      ...current,
      mobileNumbers: current.mobileNumbers.filter((_, mobileIndex) => mobileIndex !== index)
    }));
  }

  function updateAddress(index, field, value) {
    setForm((current) => {
      const addresses = [...current.addresses];
      addresses[index] = { ...addresses[index], [field]: value };
      return { ...current, addresses };
    });
  }

  function addAddress() {
    setForm((current) => ({ ...current, addresses: [...current.addresses, emptyAddress()] }));
  }

  function removeAddress(index) {
    setForm((current) => ({
      ...current,
      addresses: current.addresses.filter((_, addressIndex) => addressIndex !== index)
    }));
  }

  function updateFamilyMembers(event) {
    const ids = Array.from(event.target.selectedOptions).map((option) => Number(option.value));
    setForm((current) => ({ ...current, familyMemberIds: ids }));
  }

  async function handleCountryChange(index, value) {
    updateAddress(index, 'countryId', value);
    updateAddress(index, 'cityId', '');
    await loadCities(value);
  }

  async function handleSubmit(event) {
    event.preventDefault();
    setLoading(true);
    setError('');
    setMessage('');
    try {
      const payload = {
        name: form.name,
        dateOfBirth: form.dateOfBirth,
        nicNumber: form.nicNumber,
        mobileNumbers: form.mobileNumbers.filter((value) => value && value.trim().length > 0),
        addresses: form.addresses
          .filter((address) => address.addressLine1 && address.cityId && address.countryId)
          .map((address) => ({
            addressLine1: address.addressLine1,
            addressLine2: address.addressLine2,
            cityId: Number(address.cityId),
            countryId: Number(address.countryId)
          })),
        familyMemberIds: form.familyMemberIds
      };

      if (editingId) {
        await client.put(`/customers/${editingId}`, payload);
        setMessage('Customer updated successfully.');
      } else {
        await client.post('/customers', payload);
        setMessage('Customer created successfully.');
      }

      await refreshCustomers();
      resetForm();
    } catch (exception) {
      setError(readError(exception));
    } finally {
      setLoading(false);
    }
  }

  // ─── Async bulk upload with polling ────────────────────────────────────

  async function handleDeleteAllCustomers() {
    if (!window.confirm('⚠️ This will permanently delete ALL customers from the database. Are you sure?')) {
      return;
    }
    if (!window.confirm('This action cannot be undone. Type OK to confirm you want to delete ALL ' + totalElements.toLocaleString() + ' customers.')) {
      return;
    }
    setLoading(true);
    setError('');
    setMessage('');
    try {
      await client.delete('/customers');
      setMessage('All customers have been deleted.');
      resetForm();
      await fetchCustomers(0, '');
      setQuery('');
    } catch (exception) {
      setError(readError(exception));
    } finally {
      setLoading(false);
    }
  }

  async function handleBulkUpload(event) {
    event.preventDefault();
    if (!bulkFile) {
      setError('Choose an Excel file first.');
      return;
    }
    setLoading(true);
    setError('');
    setMessage('');
    setBulkJob(null);
    try {
      const formData = new FormData();
      formData.append('file', bulkFile);
      const response = await client.post('/customers/bulk-upload', formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
        timeout: 120000
      });
      const job = response.data;
      setBulkJob(job);
      setMessage('Import job started – tracking progress…');
      startPolling(job.jobId);
    } catch (exception) {
      setError(readError(exception));
      setLoading(false);
    }
  }

  function startPolling(jobId) {
    if (pollRef.current) clearInterval(pollRef.current);
    pollRef.current = setInterval(async () => {
      try {
        const response = await client.get(`/customers/bulk-upload/${jobId}`);
        const job = response.data;
        setBulkJob(job);
        if (job.status === 'COMPLETED' || job.status === 'FAILED') {
          clearInterval(pollRef.current);
          pollRef.current = null;
          setLoading(false);
          if (job.status === 'COMPLETED') {
            setMessage(`Import completed – ${job.created} created, ${job.updated} updated, ${job.failed} failed.`);
          } else {
            setError(`Import failed: ${job.errorMessage || 'Unknown error'}`);
          }
          await refreshCustomers();
        }
      } catch (pollError) {
        clearInterval(pollRef.current);
        pollRef.current = null;
        setLoading(false);
        setError(readError(pollError));
      }
    }, 2000);
  }

  const familyOptions = useMemo(() => customers.filter((customer) => customer.id !== editingId), [customers, editingId]);

  return (
    <div className="app-shell">
      <header className="hero">
        <div>
          <p className="eyebrow">Customer Management</p>
          <h1>Aligned customer operations with clean, reliable workflows.</h1>
          <p className="subtitle">Create, update, view, delete, and bulk import customers while preserving master-data consistency.</p>
        </div>
        <div className="hero-stats">
          <div className="stat-card">
            <span>Total Customers</span>
            <strong>{totalElements.toLocaleString()}</strong>
          </div>
          <div className="stat-card">
            <span>Countries</span>
            <strong>{countries.length}</strong>
          </div>
        </div>
      </header>

      {(message || error) && (
        <div className={error ? 'alert alert-error' : 'alert alert-success'}>{error || message}</div>
      )}

      <main className="grid-layout">
        <section className="panel table-panel">
          <div className="panel-header">
            <h2>Customer Table</h2>
            <div className="inline-actions">
              <button className="secondary-button" type="button" onClick={resetForm}>New Customer</button>
              {totalElements > 0 && (
                <button className="danger-button" type="button" disabled={loading} onClick={handleDeleteAllCustomers}>Delete All</button>
              )}
            </div>
          </div>
          <input
            className="search-input"
            placeholder="Search by name or NIC (server-side)"
            value={query}
            onChange={(event) => handleSearchChange(event.target.value)}
          />
          <div className="table-scroll">
            <table>
              <thead>
                <tr>
                  <th>Name</th>
                  <th>DOB</th>
                  <th>NIC</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {customers.map((customer) => (
                  <tr key={customer.id}>
                    <td>{customer.name}</td>
                    <td>{customer.dateOfBirth}</td>
                    <td>{customer.nicNumber}</td>
                    <td>
                      <div className="inline-actions">
                        <button type="button" className="table-action" onClick={() => handleSelectCustomer(customer.id)}>Edit</button>
                        <button type="button" className="table-action danger" onClick={() => handleDeleteCustomer(customer.id)}>Delete</button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {totalPages > 1 && (
            <div className="pagination">
              <button type="button" className="ghost-button" disabled={currentPage === 0} onClick={() => handlePageChange(currentPage - 1)}>← Prev</button>
              <span className="page-info">Page {currentPage + 1} of {totalPages.toLocaleString()} ({totalElements.toLocaleString()} records)</span>
              <button type="button" className="ghost-button" disabled={currentPage >= totalPages - 1} onClick={() => handlePageChange(currentPage + 1)}>Next →</button>
            </div>
          )}
        </section>

        <section className="workspace-column">
          <section className="panel form-panel">
            <div className="panel-header">
              <h2>{editingId ? 'Update Customer' : 'Create Customer'}</h2>
              {selectedCustomer && <span className="pill">Selected #{selectedCustomer.id}</span>}
            </div>
            <form className="stack" onSubmit={handleSubmit}>
              <div className="form-grid">
                <label>
                  Name
                  <input value={form.name} onChange={(event) => updateField('name', event.target.value)} required />
                </label>
                <label>
                  Date of birth
                  <input type="date" value={form.dateOfBirth} onChange={(event) => updateField('dateOfBirth', event.target.value)} required />
                </label>
                <label>
                  NIC number
                  <input value={form.nicNumber} onChange={(event) => updateField('nicNumber', event.target.value)} required />
                </label>
              </div>

              <div className="subsection">
                <div className="subsection-header">
                  <h3>Mobile numbers</h3>
                  <button type="button" className="ghost-button" onClick={addMobileNumber}>Add</button>
                </div>
                {form.mobileNumbers.map((value, index) => (
                  <div className="row-controls" key={`mobile-${index}`}>
                    <input value={value} onChange={(event) => updateMobileNumber(index, event.target.value)} placeholder="Optional mobile number" />
                    <button type="button" className="ghost-button danger" onClick={() => removeMobileNumber(index)}>Remove</button>
                  </div>
                ))}
              </div>

              <div className="subsection">
                <div className="subsection-header">
                  <h3>Addresses</h3>
                  <button type="button" className="ghost-button" onClick={addAddress}>Add</button>
                </div>
                {form.addresses.map((address, index) => (
                  <div className="card-subform" key={`address-${index}`}>
                    <div className="row-controls">
                      <input
                        value={address.addressLine1}
                        onChange={(event) => updateAddress(index, 'addressLine1', event.target.value)}
                        placeholder="Address line 1"
                      />
                      <button type="button" className="ghost-button danger" onClick={() => removeAddress(index)}>Remove</button>
                    </div>
                    <input
                      value={address.addressLine2}
                      onChange={(event) => updateAddress(index, 'addressLine2', event.target.value)}
                      placeholder="Address line 2"
                    />
                    <div className="grid-two">
                      <select value={address.countryId} onChange={(event) => handleCountryChange(index, Number(event.target.value))}>
                        <option value="">Select country</option>
                        {countries.map((country) => (
                          <option key={country.id} value={country.id}>{country.name}</option>
                        ))}
                      </select>
                      <select value={address.cityId} onChange={(event) => updateAddress(index, 'cityId', Number(event.target.value))}>
                        <option value="">Select city</option>
                        {(citiesByCountry[address.countryId] || []).map((city) => (
                          <option key={city.id} value={city.id}>{city.name}</option>
                        ))}
                      </select>
                    </div>
                  </div>
                ))}
              </div>

              <label>
                Family members
                <select multiple value={form.familyMemberIds.map(String)} onChange={updateFamilyMembers} size={Math.min(6, Math.max(3, familyOptions.length))}>
                  {familyOptions.map((customer) => (
                    <option key={customer.id} value={customer.id}>{customer.name} - {customer.nicNumber}</option>
                  ))}
                </select>
              </label>

              <div className="panel-actions">
                <button className="primary-button" disabled={loading} type="submit">
                  {loading ? 'Saving...' : editingId ? 'Update Customer' : 'Create Customer'}
                </button>
                {editingId && (
                  <button className="danger-button" disabled={loading} type="button" onClick={() => handleDeleteCustomer(editingId)}>
                    Delete Customer
                  </button>
                )}
              </div>
            </form>

            {selectedCustomer && (
              <div className="detail-box">
                <h3>Selected Customer Details</h3>
                <div className="detail-grid">
                  <span>Name</span><strong>{selectedCustomer.name}</strong>
                  <span>DOB</span><strong>{selectedCustomer.dateOfBirth}</strong>
                  <span>NIC</span><strong>{selectedCustomer.nicNumber}</strong>
                  <span>Phones</span><strong>{selectedCustomer.mobileNumbers.join(', ') || 'None'}</strong>
                  <span>Family</span><strong>{selectedCustomer.familyMembers.map((member) => member.name).join(', ') || 'None'}</strong>
                </div>
              </div>
            )}
          </section>

          <section className="panel bulk-panel">
            <div className="panel-header">
              <h2>Bulk Excel Import</h2>
            </div>
            <form className="stack" onSubmit={handleBulkUpload}>
              <input type="file" accept=".xlsx" onChange={(event) => setBulkFile(event.target.files?.[0] || null)} />
              <button className="primary-button" disabled={loading} type="submit">
                {loading ? 'Uploading...' : 'Upload Excel'}
              </button>
            </form>
            <p className="muted">Excel headers required: name, date of birth, nic number. Existing NIC records are updated in-place. Supports up to 1,000,000 rows.</p>

            {bulkJob && (
              <div className="bulk-progress-section">
                <div className="bulk-status-row">
                  <span className={'bulk-status-badge bulk-status-' + (bulkJob.status || '').toLowerCase()}>
                    {bulkJob.status}
                  </span>
                  <span className="muted">{bulkJob.processed.toLocaleString()} rows processed</span>
                </div>

                {(bulkJob.status === 'PROCESSING' || bulkJob.status === 'QUEUED') && (
                  <div className="progress-bar-track">
                    <div className="progress-bar-fill progress-bar-indeterminate" />
                  </div>
                )}

                <div className="bulk-summary">
                  <div><strong>{bulkJob.created.toLocaleString()}</strong><span>Created</span></div>
                  <div><strong>{bulkJob.updated.toLocaleString()}</strong><span>Updated</span></div>
                  <div><strong>{bulkJob.failed.toLocaleString()}</strong><span>Failed</span></div>
                </div>

                {bulkJob.errors && bulkJob.errors.length > 0 && (
                  <details className="bulk-errors">
                    <summary>{bulkJob.errors.length} error(s) — click to expand</summary>
                    <ul>
                      {bulkJob.errors.slice(0, 50).map((err, i) => <li key={i}>{err}</li>)}
                      {bulkJob.errors.length > 50 && <li>…and {bulkJob.errors.length - 50} more</li>}
                    </ul>
                  </details>
                )}
              </div>
            )}
          </section>
        </section>
      </main>
    </div>
  );
}

function readError(exception) {
  const response = exception?.response?.data;
  if (response?.message) {
    return response.message;
  }
  return exception?.message || 'Unexpected error';
}

export default App;