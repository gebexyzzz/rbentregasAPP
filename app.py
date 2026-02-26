import streamlit as st
import pandas as pd
import os
import base64
from streamlit_folium import st_folium
import folium
from geopy.distance import geodesic

# --- CONFIGURAÇÃO DA PÁGINA ---
st.set_page_config(page_title="RB Entregas - Restrito", layout="centered")

def get_base64(path):
    if os.path.exists(path):
        with open(path, "rb") as f: return base64.b64encode(f.read()).decode()
    return ""

# --- CONTROLE DE ACESSO (LOGIN) ---
if 'autenticado' not in st.session_state:
    st.session_state['autenticado'] = False

def login():
    st.markdown("<h2 style='text-align:center; color:white;'>🔒 Acesso Restrito</h2>", unsafe_allow_html=True)
    with st.form("login_form"):
        usuario = st.text_input("Usuário").strip()
        senha = st.text_input("Senha", type="password").strip()
        botao_login = st.form_submit_button("ENTRAR")
        
        if botao_login:
            if usuario == "RBENTREGAS" and senha == "bagio":
                st.session_state['autenticado'] = True
                st.rerun()
            else:
                st.error("Usuário ou senha incorretos.")

# Só carrega o restante se estiver logado
if not st.session_state['autenticado']:
    # Aplicar fundo mesmo na tela de login
    fundo_login = get_base64("image_eb4d18.jpg")
    st.markdown(f"""<style>.stApp {{ background: url("data:image/jpeg;base64,{fundo_login}") no-repeat center center fixed; background-size: cover; }}</style>""", unsafe_allow_html=True)
    login()
    st.stop()

# --- INÍCIO DO SISTEMA PÓS-LOGIN ---
LAT_BASE, LON_BASE = -25.5293, -49.2101 
CSV_ROTA = "rota_dia.csv"
fundo_b64 = get_base64("image_eb4d18.jpg") 
logo_b64 = get_base64("logo.png") or get_base64("logo.jpg")

if not os.path.exists(CSV_ROTA):
    pd.DataFrame(columns=["Nome", "Endereco", "Lat", "Lon"]).to_csv(CSV_ROTA, index=False)
df_rota = pd.read_csv(CSV_ROTA, dtype={'Endereco': str, 'Lat': float, 'Lon': float})

# --- CSS PERSONALIZADO ---
st.markdown(f"""
    <style>
    .stApp {{
        background: url("data:image/jpeg;base64,{fundo_b64}") no-repeat center center fixed;
        background-size: cover;
    }}
    .logo-box {{ display: flex; justify-content: center; margin-bottom: 20px; }}
    .img-logo {{ width: 220px; filter: drop-shadow(0px 8px 15px black); }}
    .img-circle {{
        width: 70px; height: 70px; border-radius: 50%; object-fit: cover;
        border: 2px solid white; box-shadow: 0px 5px 15px black;
    }}
    .card {{
        background: rgba(0, 0, 0, 0.85); padding: 15px; border-radius: 12px;
        margin-bottom: 10px; border: 1px solid #444; color: white; text-align: center;
    }}
    h3, label {{ color: white !important; text-shadow: 2px 2px 4px #000; }}
    .stButton>button {{ background: #000 !important; color: white !important; font-weight: bold; width: 100%; }}
    </style>
    """, unsafe_allow_html=True)

# --- CABEÇALHO ---
st.markdown('<div class="logo-box">', unsafe_allow_html=True)
if logo_b64: 
    st.markdown(f'<img src="data:image/png;base64,{logo_b64}" class="img-logo">', unsafe_allow_html=True)
st.markdown('</div>', unsafe_allow_html=True)

# --- MAPA PEQUENO ---
st.markdown("<h3 style='text-align:center;'>📍 Base RB Entregas</h3>", unsafe_allow_html=True)
_, col_map, _ = st.columns([1, 2, 1])
with col_map:
    m = folium.Map(location=[LAT_BASE, LON_BASE], zoom_start=15)
    folium.Marker([LAT_BASE, LON_BASE], icon=folium.Icon(color='black', icon='motorcycle', prefix='fa')).add_to(m)
    st_folium(m, width=350, height=250)

# --- CLIENTES FIÉIS ---
st.markdown("### ⭐ Clientes Fiéis")
cols = st.columns(4)

def salvar_direto(nome, endereco, lat, lon):
    nova = pd.DataFrame([[nome, str(endereco), float(lat), float(lon)]], columns=["Nome", "Endereco", "Lat", "Lon"])
    pd.concat([df_rota, nova]).to_csv(CSV_ROTA, index=False)
    st.rerun()

clientes_lista = [
    ("MEGATECH", "Rua Pref. Domingos Mocelin Neto, 704", -25.3780408, -49.0520121, "empresa_fiel1.jpg", cols[0]),
    ("VEM SJP", "Rua Dr. Claudino dos Santos, 1820", -25.5312, -49.2033, "empresa_fiel2.jpg", cols[1]),
    ("BRASIL CONV.", "Rua Joaquim Nabuco, 2197", -25.5348, -49.2045, "empresa_fiel3.jpg", cols[2]),
    ("VT SOLUÇÕES", "Avenida Ipiranga, 7464", -30.0538, -51.1748, "empresa_fiel4.jpg", cols[3])
]

for nome, end, lat, lon, img, col in clientes_lista:
    with col:
        img_data = get_base64(img)
        if img_data: st.markdown(f'<center><img src="data:image/jpeg;base64,{img_data}" class="img-circle"></center>', unsafe_allow_html=True)
        if st.button(nome): salvar_direto(nome, end, lat, lon)

# --- ADICIONAR MANUAL ---
with st.expander("➕ Adicionar Endereço Manual"):
    n_cli = st.text_input("Nome")
    n_end = st.text_input("Endereço Blindado")
    if st.button("FIXAR NA ROTA"):
        if n_cli and n_end: salvar_direto(n_cli, n_end, 0, 0)

# --- LISTA E ROTA OTIMIZADA ---
if not df_rota.empty:
    st.markdown("### 🚚 Sequência de Entregas")
    ponto_ref = (LAT_BASE, LON_BASE)
    pendentes = df_rota.to_dict('records')
    rota_ordenada = []

    while pendentes:
        proximo = min(pendentes, key=lambda x: geodesic(ponto_ref, (x['Lat'], x['Lon'])).km if x['Lat'] != 0 else 999)
        rota_ordenada.append(proximo)
        if proximo['Lat'] != 0: ponto_ref = (proximo['Lat'], proximo['Lon'])
        pendentes.remove(proximo)

    for i, item in enumerate(rota_ordenada, 1):
        st.markdown(f'<div class="card"><b>{i}º - {item["Nome"]}</b><br>{item["Endereco"]}</div>', unsafe_allow_html=True)
        c1, c2 = st.columns(2)
        link_gps = f"https://www.google.com/maps/search/?api=1&query={item['Endereco'].replace(' ', '+')}"
        c1.link_button("🧭 GPS", link_gps)
        c2.link_button("💬 ZAP", "https://wa.me/5541984607427")

    st.divider()
    
    # ROTA COMPLETA
    enderecos_url = "/".join([p['Endereco'].replace(' ', '+') for p in rota_ordenada])
    link_multi = f"https://www.google.com/maps/dir/{LAT_BASE},{LON_BASE}/{enderecos_url}"
    st.link_button("🚀 ABRIR ROTA COMPLETA NO GOOGLE", link_multi, use_container_width=True)

    if st.button("🗑️ LIMPAR TUDO"):
        pd.DataFrame(columns=["Nome", "Endereco", "Lat", "Lon"]).to_csv(CSV_ROTA, index=False)
        st.rerun()